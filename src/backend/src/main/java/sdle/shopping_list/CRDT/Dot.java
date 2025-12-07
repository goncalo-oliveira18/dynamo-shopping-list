package sdle.shopping_list.CRDT;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;

public class Dot {


    @JsonProperty("replicaId")
    public final Integer replicaId;

    @JsonProperty("seq")
    public final Integer seq;

    @JsonCreator
    public Dot(@JsonProperty("replicaId") Integer replicaId, @JsonProperty("seq") Integer seq) {
        this.replicaId = replicaId;
        this.seq = seq;
    }

    public Integer getReplicaId() {
        return replicaId;
    }

    public Integer getSeq() {
        return seq;
    }

    @Override
    public String toString() {
        return "(" + replicaId + ", " + seq + ")";
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Dot dot)) return false;
        if (replicaId != null ? !replicaId.equals(dot.replicaId) : dot.replicaId != null) return false;
        return seq != null ? seq.equals(dot.seq) : dot.seq == null;
    }

    @Override
    public int hashCode() {
        int result = replicaId != null ? replicaId.hashCode() : 0;
        result = 31 * result + (seq != null ? seq.hashCode() : 0);
        return result;
    }

}