package io.wotori.family;

import java.io.*;
import javax.net.ssl.HttpsURLConnection;

/** Optional self-hosted relay. Its credential is never used by either Telegram transport. */
final class Relay extends Mailbox {
    private final String url;
    private final Vault key;

    Relay(MainActivity a,File[] folders,String address,Vault key){
        super(a,folders);
        url=address;
        this.key=key;
    }

    private HttpsURLConnection request(String path) throws Exception {
        HttpsURLConnection conn=connect(url+path);
        conn.setRequestProperty("Authorization","Bearer "+key.read(url));
        guard();
        return conn;
    }

    @Override int verify() throws Exception {
        HttpsURLConnection conn=request("/check");
        try{
            int code=conn.getResponseCode();
            String parent=conn.getHeaderField("X-Parent");
            if(code==204)return R.string.bot_ready;
            if(code==401)return R.string.key_rejected;
            if(code==502 && "0".equals(parent))return R.string.check_mom;
            if(code==502 && "1".equals(parent))return R.string.check_dad;
            return R.string.check_failed;
        }finally{conn.disconnect();}
    }

    private void post(String path,File f) throws Exception {
        HttpsURLConnection conn=request(path);
        try{
            conn.setRequestMethod("POST");
            conn.setDoOutput(true);
            conn.setFixedLengthStreamingMode(f==null?0:f.length());
            conn.setRequestProperty("Content-Type","application/octet-stream");
            try(OutputStream out=conn.getOutputStream()){
                guard();
                if(f!=null)java.nio.file.Files.copy(f.toPath(),out);
            }
            if(conn.getResponseCode()!=200)throw new IOException();
        }finally{conn.disconnect();}
    }

    @Override void upload(File f,int who,boolean movie) throws Exception {
        post("/out/"+who+"/"+(movie?"video":"voice"),f);
    }

    @Override int receive() throws Exception {
        HttpsURLConnection conn=request("/next");
        String id;
        int parent;
        try{
            if(conn.getResponseCode()==204)return -1;
            if(conn.getResponseCode()!=200)throw new IOException();
            id=conn.getHeaderField("X-Id");
            parent=Integer.parseInt(conn.getHeaderField("X-Parent"));
            String type=conn.getHeaderField("X-Kind");
            if(id==null||!id.matches("[0-9]{1,15}") || parent<0 || parent>1 ||
                    !("video".equals(type)||"voice".equals(type)))throw new IOException();
            download(conn,parent,"in-"+id+(type.equals("video")?".mp4":".m4a"));
        }finally{conn.disconnect();}
        post("/ack/"+id,null);
        return parent;
    }
}
