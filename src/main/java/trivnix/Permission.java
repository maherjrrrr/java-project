package trivnix;

/** Everything a person can be allowed to do. Each role gets a subset (see Role.can). */
public enum Permission {
    MANAGE_USERS,
    VIEW_LOG,
    POST_ENTRY,
    VIEW_REPORTS,
    MANAGE_ACCOUNTS,
    APPROVE_SUPPLIER,
    ADD_SUPPLIER,
    VIEW_SUPPLIERS,
    ADD_AGENT,
    VIEW_AGENTS,
    LOG_VISIT,
    CREATE_VOUCHER,
    VIEW_VOUCHERS,
    SEE_PRICES,
    APPROVE_VOUCHER,
    DELETE_VOUCHER,
    RESTORE_VOUCHER
}
