package io.wotori.family;

import android.content.SharedPreferences;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONArray;
import org.json.JSONObject;

import static io.wotori.family.MessageRoute.Family;

/** On-device Bot API client. No user-supplied host, webhooks or relay requests. */
final class FamilyBot extends Mailbox {
    private static final String API="https://api.telegram.org/";
    private final Family family;
    private final Vault secret;
    private final SharedPreferences prefs;
    private final String profile;
    private final String cursor;
    private final File cache;

    FamilyBot(MainActivity a,File[] dirs,Family family,Vault secret,String profile){
        super(a,dirs);
        this.family=family;
        this.secret=secret;
        this.profile=profile;
        this.cursor="bot-offset-"+profile;
        this.prefs=a.getSharedPreferences("parent",0);
        this.cache=a.getCacheDir();
    }

    private HttpsURLConnection endpoint(String path,boolean download) throws Exception {
        guard();
        String token=secret.read(profile);
        if(!valid(token))throw new IOException();
        return connect(API+(download?"file/":"")+"bot"+token+"/"+path);
    }

    static boolean valid(String token){return token.matches("[1-9][0-9]{4,15}:[A-Za-z0-9_-]{25,128}");}

    private Object response(HttpsURLConnection conn) throws Exception {
        if(conn.getResponseCode()!=200)throw new IOException();
        try(InputStream in=conn.getInputStream(); ByteArrayOutputStream bytes=new ByteArrayOutputStream()){
            byte[] buf=new byte[8192];
            int n;
            while((n=in.read(buf))!=-1){
                guard();
                if(bytes.size()+n>2_000_000)throw new IOException();
                bytes.write(buf,0,n);
            }
            JSONObject json=new JSONObject(bytes.toString("UTF-8"));
            if(!json.getBoolean("ok"))throw new IOException();
            return json.get("result");
        }
    }

    private Object call(String method,JSONObject args) throws Exception {
        HttpsURLConnection conn=endpoint(method,false);
        try{
            byte[] data=args.toString().getBytes(StandardCharsets.UTF_8);
            conn.setRequestMethod("POST");
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type","application/json");
            conn.setFixedLengthStreamingMode(data.length);
            guard();
            try(OutputStream out=conn.getOutputStream()){out.write(data);}
            return response(conn);
        }finally{conn.disconnect();}
    }

    private JSONObject chat(long id) throws Exception {
        JSONObject chat=(JSONObject)call("getChat",new JSONObject().put("chat_id",id));
        if(chat.getLong("id")!=id)throw new IOException();
        return chat;
    }

    private JSONObject member(long id) throws Exception {
        return (JSONObject)call("getChatMember",new JSONObject().put("chat_id",family.group).put("user_id",id));
    }

    private boolean groupReady() throws Exception {
        return BotPolicy.ready(family,chat(family.group),member(family.mom),member(family.dad),
                ((Number)call("getChatMemberCount",new JSONObject().put("chat_id",family.group))).intValue());
    }

    @Override int verify() throws Exception {
        if(!((JSONObject)call("getMe",new JSONObject())).getBoolean("is_bot"))return R.string.key_rejected;
        JSONObject hook=(JSONObject)call("getWebhookInfo",new JSONObject());
        if(!hook.optString("url").isEmpty())return R.string.webhook_error;
        if(family.shared()){
            try{return groupReady()?R.string.group_ready:R.string.group_error;}
            catch(Exception e){return R.string.group_error;}
        }
        for(int i=0;i<2;i++){
            try{if("private".equals(chat(family.destination(i)).getString("type")))continue;}
            catch(Exception ignored){}
            return i==0?R.string.check_mom:R.string.check_dad;
        }
        return R.string.bot_ready;
    }

    @Override void upload(File source,int who,boolean movie) throws Exception {
        File encoded=movie?SquareNote.encode(source,cache):source;
        try{
            guard();
            if(family.shared()){
                boolean ready;
                try{ready=groupReady();}catch(Exception e){ready=false;}
                if(!ready)throw new GroupUnavailable();
            }
            sendMedia(encoded,family.destination(who),movie);
        }finally{if(movie)encoded.delete();}
    }

    private void sendMedia(File f,long target,boolean movie) throws Exception {
        if(f.length()<1 || f.length()>LIMIT)throw new IOException();
        String boundary=UUID.randomUUID().toString();
        String field=movie?"video_note":"voice";
        String type=movie?"video/mp4":"audio/mp4";
        String part="--"+boundary+"\r\nContent-Disposition: form-data; name=\"";
        byte[] head=(part+"chat_id\"\r\n\r\n"+target+"\r\n"+
                part+"protect_content\"\r\n\r\ntrue\r\n"+
                part+field+"\"; filename=\"note."+(movie?"mp4":"m4a")+"\"\r\nContent-Type: "+type+"\r\n\r\n")
                .getBytes(StandardCharsets.US_ASCII);
        byte[] tail=("\r\n--"+boundary+"--\r\n").getBytes(StandardCharsets.US_ASCII);
        HttpsURLConnection conn=endpoint(movie?"sendVideoNote":"sendVoice",false);
        try{
            conn.setRequestMethod("POST");
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type","multipart/form-data; boundary="+boundary);
            conn.setFixedLengthStreamingMode(head.length+f.length()+tail.length);
            guard();
            try(InputStream in=new FileInputStream(f);OutputStream out=conn.getOutputStream()){
                out.write(head);
                byte[] buf=new byte[16384];
                int n;
                while((n=in.read(buf))!=-1){guard();out.write(buf,0,n);}
                out.write(tail);
            }
            JSONObject sent=(JSONObject)response(conn);
            if(sent.getJSONObject("chat").getLong("id")!=target || !sent.has(field))throw new IOException();
        }finally{conn.disconnect();}
    }

    @Override int receive() throws Exception {
        long offset=prefs.getLong(cursor,0);
        JSONArray results=(JSONArray)call("getUpdates",new JSONObject().put("offset",offset).put("limit",25)
                .put("timeout",0).put("allowed_updates",new JSONArray().put("message")));
        for(int i=0;i<results.length();i++){
            JSONObject update=results.getJSONObject(i);
            long id=update.getLong("update_id");
            JSONObject msg=update.optJSONObject("message");
            int parent=BotPolicy.author(msg,family);
            boolean accepted=false;
            if(parent>=0){
                boolean video=msg.has("video_note");
                JSONObject media=msg.optJSONObject(video?"video_note":"voice");
                if(media!=null && media.optInt("duration")>0 && media.optInt("duration")<=60 &&
                        media.optLong("file_size",0)<=LIMIT && media.has("file_id")){
                    JSONObject file=(JSONObject)call("getFile",new JSONObject().put("file_id",media.getString("file_id")));
                    String path=file.optString("file_path");
                    if(file.optLong("file_size",0)<=LIMIT && path.matches("[A-Za-z0-9_/-]+[.][a-zA-Z0-9]+")){
                        HttpsURLConnection c=endpoint(path,true);
                        try{
                            if(c.getResponseCode()!=200)throw new IOException();
                            download(c,parent,"in-"+parent+"-"+id+(video?".mp4":".ogg"));
                            accepted=true;
                        }finally{c.disconnect();}
                    }
                }
            }
            guard();
            prefs.edit().putLong(cursor,id+1).apply();
            if(accepted)return parent;
        }
        return -1;
    }
}
