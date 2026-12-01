package trivnix;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The chart of accounts as a tree. Parent totals, depth and the printing order are all worked out by recursion. */
public final class AccountTree {
    public static final class Node {
        public final Account account;
        public final List<Node> children = new ArrayList<>();
        public BigDecimal debit = BigDecimal.ZERO;
        public BigDecimal credit = BigDecimal.ZERO;

        Node(Account account) {
            this.account = account;
        }
    }

    /** A node and how deep it is (0 for a top-level account), in printing order. */
    public record Row(Node node, int level) {
    }

    private final List<Node> roots = new ArrayList<>();
    private final Map<String, Node> byCode = new LinkedHashMap<>();

    public AccountTree(List<Account> accounts) {
        for (Account a : accounts) {
            byCode.put(a.code, new Node(a));
        }
        for (Node n : byCode.values()) {
            Node parent = byCode.get(n.account.parentCode);
            if (parent == null) {
                roots.add(n);
            } else {
                parent.children.add(n);
            }
        }
    }

    public Node find(String code) {
        return byCode.get(code);
    }

    public List<Node> roots() {
        return roots;
    }

    /** own maps an account code to {debit, credit} posted directly to it. Every parent ends up with the sum of its children. */
    public void load(Map<String, BigDecimal[]> own) {
        for (Node root : roots) {
            rollUp(root, own);
        }
    }

    private void rollUp(Node n, Map<String, BigDecimal[]> own) {
        BigDecimal[] mine = own.get(n.account.code);
        n.debit = mine == null ? BigDecimal.ZERO : mine[0];
        n.credit = mine == null ? BigDecimal.ZERO : mine[1];
        for (Node child : n.children) {          // base case: an account with no children skips this loop
            rollUp(child, own);
            n.debit = n.debit.add(child.debit);
            n.credit = n.credit.add(child.credit);
        }
    }

    /** How many levels the tree has: a lone account is 1, an account with children is 1 + its deepest child. */
    public int depth() {
        int deepest = 0;
        for (Node root : roots) {
            deepest = Math.max(deepest, depth(root));
        }
        return deepest;
    }

    private static int depth(Node n) {
        int deepest = 0;
        for (Node child : n.children) {
            deepest = Math.max(deepest, depth(child));
        }
        return 1 + deepest;
    }

    /** Every account, each parent before its children, with its level. */
    public List<Row> flatten() {
        List<Row> out = new ArrayList<>();
        for (Node root : roots) {
            flatten(root, 0, out);
        }
        return out;
    }

    private static void flatten(Node n, int level, List<Row> out) {
        out.add(new Row(n, level));
        for (Node child : n.children) {
            flatten(child, level + 1, out);
        }
    }

    /** The codes of this account and of everything below it. */
    public static List<String> codesUnder(Node n) {
        List<String> codes = new ArrayList<>();
        codes.add(n.account.code);
        for (Node child : n.children) {
            codes.addAll(codesUnder(child));
        }
        return codes;
    }
}
