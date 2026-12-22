package io.wotori.family;

import org.json.JSONObject;
import io.wotori.family.MessageRoute.Family;

final class BotPolicy {
    static boolean ready(Family family,JSONObject room,JSONObject mom,JSONObject dad,int count){
        String type=room.optString("type");
        return family.shared() && room.optLong("id")==family.group && count==3
                && ("group".equals(type) || "supergroup".equals(type))
                && !room.has("username") && !room.has("active_usernames") && !room.has("linked_chat_id")
                && member(mom,family.mom) && member(dad,family.dad);
    }

    private static boolean member(JSONObject obj,long expected){
        JSONObject user=obj.optJSONObject("user");
        String role=obj.optString("status");
        return user!=null && user.optLong("id")==expected && !user.optBoolean("is_bot",true)
                && ("member".equals(role)||"creator".equals(role)||"administrator".equals(role));
    }

    static int author(JSONObject message,Family family){
        if(message==null || message.has("forward_origin") || message.has("via_bot") ||
                message.has("sender_chat") || message.has("is_automatic_forward"))return -1;
        JSONObject from=message.optJSONObject("from"),chat=message.optJSONObject("chat");
        if(from==null || chat==null || from.optBoolean("is_bot",true))return -1;
        return family.author(chat.optLong("id"),chat.optString("type"),from.optLong("id"));
    }

    static Family pair(org.json.JSONArray updates,String code,boolean group){
        long[] parents=new long[2];
        long room=0;
        for(int i=0;i<updates.length();i++){
            JSONObject update=updates.optJSONObject(i);
            JSONObject msg=update==null?null:update.optJSONObject("message");
            if(msg==null || msg.has("forward_origin") || msg.has("sender_chat") || msg.has("via_bot"))continue;
            String command=msg.optString("text").trim();
            int role=command.equals("/mom_"+code)?0:command.equals("/dad_"+code)?1:-1;
            if(role<0)continue;
            JSONObject from=msg.optJSONObject("from"),chat=msg.optJSONObject("chat");
            if(from==null || chat==null || from.optBoolean("is_bot",true))continue;
            long id=from.optLong("id"),chatId=chat.optLong("id");
            String type=chat.optString("type");
            if(group){
                if(!("group".equals(type)||"supergroup".equals(type)) || chatId>=0)continue;
                if(room!=0 && room!=chatId)return null;
                room=chatId;
            }else if(!"private".equals(type) || chatId!=id)continue;
            if(parents[role]!=0 && parents[role]!=id)return null;
            parents[role]=id;
        }
        try{return new Family(parents[0],parents[1],room);}
        catch(IllegalArgumentException invalid){return null;}
    }
}
