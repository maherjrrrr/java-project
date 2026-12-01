package trivnix;

/** A person who can sign in. Only the password HASH is stored. */
public final class User {
    public final String username;
    public String fullName;
    public Role role;
    public String passwordHash;
    public boolean active;
    public boolean mustChangePassword;

    public User(String username, String fullName, Role role, String passwordHash, boolean active, boolean mustChangePassword) {
        this.username = username;
        this.fullName = fullName;
        this.role = role;
        this.passwordHash = passwordHash;
        this.active = active;
        this.mustChangePassword = mustChangePassword;
    }

    String[] toRow() {
        return new String[] {username, fullName, role.name(), passwordHash, String.valueOf(active), String.valueOf(mustChangePassword)};
    }

    static User fromRow(String[] r) {
        return new User(r[0], r[1], Role.parse(r[2]), r[3], Boolean.parseBoolean(r[4]), Boolean.parseBoolean(r[5]));
    }
}
