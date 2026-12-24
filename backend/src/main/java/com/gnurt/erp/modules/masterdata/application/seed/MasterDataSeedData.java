package com.gnurt.erp.modules.masterdata.application.seed;

import com.gnurt.erp.modules.masterdata.domain.AccountType;
import com.gnurt.erp.modules.masterdata.domain.NormalBalance;

import java.util.List;

/**
 * Standard Chart of Accounts seed (docs/01-domain-overview.md §3).
 */
public final class MasterDataSeedData {

    private MasterDataSeedData() {
    }

    public record AccountSeed(String code, String name, AccountType type, NormalBalance normalBalance) {
    }

    public static final String COMPANY_NAME = "Gnurt Distribution Co., Ltd.";
    public static final String BASE_CURRENCY = "VND";

    public static final List<AccountSeed> CHART_OF_ACCOUNTS = List.of(
            new AccountSeed("1010", "Cash on Hand", AccountType.ASSET, NormalBalance.DEBIT),
            new AccountSeed("1020", "Bank Account", AccountType.ASSET, NormalBalance.DEBIT),
            new AccountSeed("1100", "Accounts Receivable (AR)", AccountType.ASSET, NormalBalance.DEBIT),
            new AccountSeed("1200", "Inventory", AccountType.ASSET, NormalBalance.DEBIT),
            new AccountSeed("1310", "Input VAT Receivable", AccountType.ASSET, NormalBalance.DEBIT),
            new AccountSeed("2010", "Accounts Payable (AP)", AccountType.LIABILITY, NormalBalance.CREDIT),
            new AccountSeed("2020", "GRNI Clearing", AccountType.LIABILITY, NormalBalance.CREDIT),
            new AccountSeed("2110", "Output VAT Payable", AccountType.LIABILITY, NormalBalance.CREDIT),
            new AccountSeed("2210", "Salaries Payable", AccountType.LIABILITY, NormalBalance.CREDIT),
            new AccountSeed("3010", "Owner's Equity", AccountType.EQUITY, NormalBalance.CREDIT),
            new AccountSeed("3020", "Retained Earnings", AccountType.EQUITY, NormalBalance.CREDIT),
            new AccountSeed("4010", "Sales Revenue", AccountType.REVENUE, NormalBalance.CREDIT),
            new AccountSeed("4020", "Sales Returns & Allowances", AccountType.REVENUE, NormalBalance.DEBIT),
            new AccountSeed("5010", "Cost of Goods Sold (COGS)", AccountType.EXPENSE, NormalBalance.DEBIT),
            new AccountSeed("5020", "Inventory Adjustment Loss", AccountType.EXPENSE, NormalBalance.DEBIT),
            new AccountSeed("5030", "Inventory Adjustment Gain", AccountType.REVENUE, NormalBalance.CREDIT),
            new AccountSeed("5110", "Salaries & Wages Expense", AccountType.EXPENSE, NormalBalance.DEBIT),
            new AccountSeed("5190", "General Operating Expense", AccountType.EXPENSE, NormalBalance.DEBIT)
    );
}
