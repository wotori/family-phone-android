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
}
