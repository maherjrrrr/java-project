package trivnix;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/** Suppliers (who we buy from) and agents (who book through us). */
public final class PartnerService {
    private final Context ctx;

    public PartnerService(Context ctx) {
        this.ctx = ctx;
    }

    // ---------- suppliers ----------

    /** A supplier added by finance is approved at once; one added by anyone else waits for approval. */
    public Supplier addSupplier(User user, String name, String address, String bankDetails, String phone) {
        ctx.need(user, Permission.ADD_SUPPLIER);
        String n = Validator.text(name, "The supplier name", 2, 80);
        for (Supplier s : ctx.db.suppliers) {
            if (s.name.equalsIgnoreCase(n)) {
                throw new ValidationException("A supplier with that name already exists.");
            }
        }
        String addr = Validator.text(address, "The address", 0, 200);
        String bank = Validator.text(bankDetails, "The bank details", 0, 200);
        String tel = Validator.phone(phone);
        Supplier.Status status = user.role.can(Permission.APPROVE_SUPPLIER) ? Supplier.Status.APPROVED : Supplier.Status.PENDING;
        Supplier s = new Supplier(nextSupplierId(), n, addr, bank, tel, status, user.username);
        ctx.db.suppliers.add(s);
        ctx.record(user.username, "SUPPLIER_ADDED", n + " (" + status + ")");
        ctx.db.save();
        return s.viewFor(user.role);
    }

    /** An edit by someone who cannot approve sends an approved supplier back to pending. Finance keeps the approval. */
    public Supplier editSupplier(User user, int id, String address, String bankDetails, String phone) {
        ctx.need(user, Permission.ADD_SUPPLIER);
        Supplier s = supplier(id);
        String addr = Validator.text(address, "The address", 0, 200);
        String bank = Validator.text(bankDetails, "The bank details", 0, 200);
        String tel = Validator.phone(phone);
        s.address = addr;
        s.bankDetails = bank;
        s.phone = tel;
        if (!user.role.can(Permission.APPROVE_SUPPLIER) && s.status == Supplier.Status.APPROVED) {
            s.status = Supplier.Status.PENDING;
        }
        ctx.record(user.username, "SUPPLIER_EDITED", s.name + " (" + s.status + ")");
        ctx.db.save();
        return s.viewFor(user.role);
    }

    public void decide(User user, int id, boolean approve) {
        ctx.need(user, Permission.APPROVE_SUPPLIER);
        Supplier s = supplier(id);
        s.status = approve ? Supplier.Status.APPROVED : Supplier.Status.REJECTED;
        ctx.record(user.username, approve ? "SUPPLIER_APPROVED" : "SUPPLIER_REJECTED", s.name);
        ctx.db.save();
    }

    public List<Supplier> listSuppliers(User user) {
        ctx.need(user, Permission.VIEW_SUPPLIERS);
        List<Supplier> out = new ArrayList<>();
        for (Supplier s : ctx.db.suppliers) {
            out.add(s.viewFor(user.role));
        }
        return out;
    }

    public Supplier supplier(int id) {
        for (Supplier s : ctx.db.suppliers) {
            if (s.id == id) {
                return s;
            }
        }
        throw new ValidationException("There is no supplier with that number.");
    }

    private int nextSupplierId() {
        int max = 0;
        for (Supplier s : ctx.db.suppliers) {
            max = Math.max(max, s.id);
        }
        return max + 1;
    }

    // ---------- agents ----------

    public Agent addAgent(User user, String name, String area, String phone, String email, String percentage) {
        ctx.need(user, Permission.ADD_AGENT);
        String n = Validator.text(name, "The agent name", 2, 80);
        for (Agent a : ctx.db.agents) {
            if (a.name.equalsIgnoreCase(n)) {
                throw new ValidationException("An agent with that name already exists.");
            }
        }
        String region = Validator.text(area, "The area", 0, 80);
        String tel = Validator.phone(phone);
        String mail = Validator.email(email);
        BigDecimal pct = Validator.percentage(percentage);
        int max = 0;
        for (Agent a : ctx.db.agents) {
            max = Math.max(max, a.id);
        }
        Agent agent = new Agent(max + 1, n, region, tel, mail, pct, 0, 0, user.username);
        ctx.db.agents.add(agent);
        ctx.record(user.username, "AGENT_ADDED", n);
        ctx.db.save();
        return agent;
    }

    public void logVisit(User user, int agentId) {
        ctx.need(user, Permission.LOG_VISIT);
        Agent a = agent(agentId);
        a.visits++;
        ctx.record(user.username, "AGENT_VISIT", a.name);
        ctx.db.save();
    }

    public List<Agent> listAgents(User user) {
        ctx.need(user, Permission.VIEW_AGENTS);
        return new ArrayList<>(ctx.db.agents);
    }

    public Agent agent(int id) {
        for (Agent a : ctx.db.agents) {
            if (a.id == id) {
                return a;
            }
        }
        throw new ValidationException("There is no agent with that number.");
    }
}
