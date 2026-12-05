package pl.awguilds;

public enum Rank {
    LEADER("Szef"),
    VICE("Wiceszef"),
    MEMBER("Członek");

    private final String label;

    Rank(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    public boolean canManage() {
        return this != MEMBER;
    }
}
