package io.wotori.family;

import org.json.JSONObject;
import io.wotori.family.MessageRoute.Family;

/** Run on Android for the same JSON parser as the app. No network or account. */
public final class BotPolicyTest {
    static JSONObject member(long id) throws Exception {
        JSONObject user=new JSONObject().put("id",id).put("is_bot",false);
        return new JSONObject().put("status","member").put("user",user);
    }

    static void check(boolean condition){
        if(!condition)throw new AssertionError();
    }

    public static void main(String[] args) throws Exception {
        Family family=new Family(101,102,-9876543210123L);
        JSONObject room=new JSONObject().put("type","supergroup").put("id",family.group);
        JSONObject mom=member(101),dad=member(102);
        check(BotPolicy.ready(family,room,mom,dad,3));
        check(!BotPolicy.ready(family,room,mom,dad,4));
        check(!BotPolicy.ready(family,room,mom,member(103),3));
        check(!BotPolicy.ready(family,room,mom,member(102).put("status","left"),3));
        for(String key:new String[]{"username","active_usernames","linked_chat_id"}){
            check(!BotPolicy.ready(family,room.put(key,"other"),mom,dad,3));
            room.remove(key);
        }
        JSONObject note=new JSONObject().put("chat",room).put("from",mom.getJSONObject("user"));
        check(BotPolicy.author(note,family)==0);
        for(String key:new String[]{"forward_origin","via_bot","sender_chat","is_automatic_forward"}){
            check(BotPolicy.author(note.put(key,true),family)==-1);
            note.remove(key);
        }
        check(BotPolicy.author(note.put("from",dad.getJSONObject("user")),family)==1);
        check(BotPolicy.author(note.put("from",member(103).getJSONObject("user")),family)==-1);
        check(BotPolicy.author(note.put("from",mom.getJSONObject("user").put("is_bot",true)),family)==-1);
        check(BotPolicy.author(null,family)==-1);
        System.out.println("Group membership and incoming sender checks OK");
    }
}
