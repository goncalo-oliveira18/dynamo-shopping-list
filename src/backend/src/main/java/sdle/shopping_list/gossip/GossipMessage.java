package sdle.shopping_list.gossip;

import com.google.gson.Gson;
import java.util.List;

/**
 * Message sent during gossip containing membership information.
 */
public class GossipMessage {
    private List<MembershipEntry> members;

    public GossipMessage(List<MembershipEntry> members) {
        this.members = members;
    }

    public List<MembershipEntry> getMembers() {
        return members;
    }

    public void setMembers(List<MembershipEntry> members) {
        this.members = members;
    }

    public String toJson() {
        return new Gson().toJson(this);
    }

    public static GossipMessage fromJson(String json) {
        return new Gson().fromJson(json, GossipMessage.class);
    }
}