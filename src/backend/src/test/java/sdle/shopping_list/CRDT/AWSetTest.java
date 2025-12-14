package sdle.shopping_list.CRDT;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class AWSetTest {

    @Test
    void localAddStoresElementAndDot() {
        AWSet<String> set = new AWSet<>(1, null, null);

        set.add("apple");

        assertTrue(set.contains("apple"));
        assertEquals(1, set.getElements().size());
        assertEquals(1, set.getCausalContext().size());
        assertEquals(1, set.getCausalContext().iterator().next().getSeq());
    }

    @Test
    void localRemoveDropsElementButKeepsDotInContext() {
        AWSet<String> set = new AWSet<>(1, null, null);

        set.add("apple");
        set.remove("apple");

        assertFalse(set.contains("apple"));
        assertTrue(set.getElements().isEmpty());
        assertEquals(1, set.getCausalContext().size(), "Remove should leave the dot in context");
    }

    @Test
    void observedRemoveWinsAfterMerge() {
        AWSet<String> s1 = new AWSet<>(1, null, null);
        AWSet<String> s2 = new AWSet<>(2, null, null);

        // s1 adds
        s1.add("apple");

        // s2 merges => sees add
        s2.merge(s1);
        assertTrue(s2.contains("apple"));

        // s2 removes after seeing add
        s2.remove("apple");

        // Merge back: remove MUST win
        s1.merge(s2);

        assertFalse(s1.contains("apple"));
    }

    @Test
    void concurrentAddAndRemove_AddWins() {
        AWSet<String> s1 = new AWSet<>(1, null, null);
        AWSet<String> s2 = new AWSet<>(2, null, null);

        // Both replicas start empty, so independent

        s1.add("banana");   // dot (1,1)
        s2.remove("banana"); // remove without having seen the add

        // Merge: add must win
        s1.merge(s2);

        assertTrue(s1.contains("banana"));
    }

    @Test
    void concurrentAddsKeepAllDots() {
        AWSet<String> s1 = new AWSet<>(1, null, null);
        AWSet<String> s2 = new AWSet<>(2, null, null);

        s1.add("cat"); // (1,1)
        s2.add("cat"); // (2,1)

        // After merge both dots must remain → element present
        s1.merge(s2);

        assertTrue(s1.contains("cat"));
        assertEquals(1, s1.getElements().size());
        assertEquals(2, s1.getCausalContext().size(), "Two dots should remain after merge");
    }

    @Test
    void mergePreservesElementsUnknownInOtherReplica() {
        AWSet<String> s1 = new AWSet<>(1, null, null);
        AWSet<String> s2 = new AWSet<>(2, null, null);

        s1.add("x"); // (1,1)

        // s2 does NOT merge before s1 adds → does not know dot(1,1)

        // merge
        s2.merge(s1);

        // s2 must now contain "x"
        assertTrue(s2.contains("x"));
    }

    @Test
    void mergePreservesElementsUnknownHere() {
        AWSet<String> s1 = new AWSet<>(1, null, null);
        AWSet<String> s2 = new AWSet<>(2, null, null);

        s2.add("y"); // (2,1)

        // s1 does NOT see this dot before merge

        s1.merge(s2);

        assertTrue(s1.contains("y"));
    }

    @Test
    void mergeCombinesCausalContexts() {
        AWSet<String> s1 = new AWSet<>(1, null, null);
        AWSet<String> s2 = new AWSet<>(2, null, null);

        s1.add("apple"); // (1,1)
        s2.add("banana"); // (2,1)

        s1.merge(s2);

        // causal context must have 2 dots
        // (1,1) and (2,1)
        assertEquals(2, s1.getCausalContext().size());
    }

    @Test
    void removeAfterMergeRemovesAllDotsForElement() {
        AWSet<String> s1 = new AWSet<>(1, null, null);
        AWSet<String> s2 = new AWSet<>(2, null, null);

        // both add same element but with diff dots
        s1.add("mango"); // (1,1)
        s2.add("mango"); // (2,1)

        // merge → element has two dots
        s1.merge(s2);

        // remove only removes by element, not by dot
        s1.remove("mango");

        assertFalse(s1.contains("mango"));
        assertTrue(s1.getElements().isEmpty());
        assertEquals(2, s1.getCausalContext().size(), "Dots remain recorded after remove");
    }

    @Test
    void removeAfterObservedAddWinsAcrossMerge() {
        AWSet<String> s1 = new AWSet<>(1, null, null);
        AWSet<String> s2 = new AWSet<>(2, null, null);

        s1.add("zebra");

        // s2 sees add
        s2.merge(s1);

        // s2 removes
        s2.remove("zebra");

        // back to s1: since s2 observed the dot, remove wins
        s1.merge(s2);

        assertFalse(s1.contains("zebra"));
    }

    @Test
    void mergeIsIdempotentAndCommutative() {
        AWSet<String> a = new AWSet<>(1, null, null);
        AWSet<String> b = new AWSet<>(2, null, null);

        a.add("apple");
        b.add("banana");

        AWSet<String> mergeAB = new AWSet<>(1, a.getSet(), a.getCausalContext());
        mergeAB.merge(b);

        AWSet<String> mergeBA = new AWSet<>(2, b.getSet(), b.getCausalContext());
        mergeBA.merge(a);

        assertEquals(mergeAB.getElements(), mergeBA.getElements(), "Merge should be commutative");

        mergeAB.merge(b);
        assertEquals(2, mergeAB.getElements().size(), "Merging same state twice should not duplicate elements");
    }
}
