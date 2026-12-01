package trivnix;

import java.util.ArrayList;
import java.util.List;

/** Creating users and changing their role or status. Only the administrator may do any of this. */
public final class UserService {
    private final Context ctx;

    public UserService(Context ctx) {
        this.ctx = ctx;
    }

    /** The new user must choose their own password at the first sign-in. */
    public User create(User admin, String username, String fullName, Role role, String temporaryPassword) {
        ctx.need(admin, Permission.MANAGE_USERS);
        String name = Validator.username(username);
        String person = Validator.personName(fullName);
        if (role == null) {
            throw new ValidationException("Choose a role.");
        }
        for (User u : ctx.db.users) {
            if (u.username.equals(name)) {
                throw new ValidationException("That username is already used.");
            }
            if (u.fullName.equalsIgnoreCase(person)) {
                throw new ValidationException("A user with that name already exists.");
            }
        }
        Validator.password(temporaryPassword, name);
        User created = new User(name, person, role, PasswordHasher.hash(temporaryPassword), true, true);
        ctx.db.users.add(created);
        ctx.record(admin.username, "USER_CREATED", name + " as " + role);
        ctx.db.save();
        return created;
    }

    public void setActive(User admin, String username, boolean active) {
        ctx.need(admin, Permission.MANAGE_USERS);
        User target = find(username);
        if (target.username.equals(admin.username) && !active) {
            throw new ValidationException("You cannot disable your own account.");
        }
        if (!active && target.role == Role.ADMIN && activeAdmins() <= 1) {
            throw new ValidationException("The last active administrator cannot be disabled.");
        }
        target.active = active;
        ctx.record(admin.username, active ? "USER_ENABLED" : "USER_DISABLED", target.username);
        ctx.db.save();
    }

    public void setRole(User admin, String username, Role role) {
        ctx.need(admin, Permission.MANAGE_USERS);
        User target = find(username);
        if (role == null) {
            throw new ValidationException("Choose a role.");
        }
        if (target.role == Role.ADMIN && role != Role.ADMIN && activeAdmins() <= 1) {
            throw new ValidationException("The last active administrator cannot be changed to another role.");
        }
        target.role = role;
        ctx.record(admin.username, "USER_ROLE", target.username + " now " + role);
        ctx.db.save();
    }

    public List<User> list(User admin) {
        ctx.need(admin, Permission.MANAGE_USERS);
        return new ArrayList<>(ctx.db.users);
    }

    private User find(String username) {
        String key = username == null ? "" : username.strip().toLowerCase();
        for (User u : ctx.db.users) {
            if (u.username.equals(key)) {
                return u;
            }
        }
        throw new ValidationException("There is no user with that username.");
    }

    private int activeAdmins() {
        int count = 0;
        for (User u : ctx.db.users) {
            if (u.role == Role.ADMIN && u.active) {
                count++;
            }
        }
        return count;
    }
}
