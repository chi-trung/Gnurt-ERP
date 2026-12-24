package com.gnurt.erp.modules.masterdata.application.seed;

import com.gnurt.erp.modules.masterdata.application.seed.MasterDataSeedData.AccountSeed;
import com.gnurt.erp.modules.masterdata.domain.Account;
import com.gnurt.erp.modules.masterdata.domain.CompanySettings;
import com.gnurt.erp.modules.masterdata.infrastructure.AccountRepository;
import com.gnurt.erp.modules.masterdata.infrastructure.CompanySettingsRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Idempotent master data seed: the Gnurt Distribution company profile and the 18 standard
 * Chart of Accounts rows (docs/01-domain-overview.md §3).
 */
@Component
@ConditionalOnProperty(prefix = "app.seed", name = "enabled", havingValue = "true", matchIfMissing = true)
public class MasterDataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(MasterDataSeeder.class);

    private final CompanySettingsRepository companySettingsRepository;
    private final AccountRepository accountRepository;

    public MasterDataSeeder(CompanySettingsRepository companySettingsRepository,
                            AccountRepository accountRepository) {
        this.companySettingsRepository = companySettingsRepository;
        this.accountRepository = accountRepository;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        seed();
    }

    @Transactional
    public void seed() {
        if (companySettingsRepository.findFirstByOrderByCreatedAtAsc().isEmpty()) {
            CompanySettings settings = new CompanySettings(MasterDataSeedData.COMPANY_NAME,
                    MasterDataSeedData.BASE_CURRENCY);
            settings.update(null, null, null, "Ho Chi Minh City, Vietnam", null, null, null);
            companySettingsRepository.save(settings);
        }
        int created = 0;
        for (AccountSeed seed : MasterDataSeedData.CHART_OF_ACCOUNTS) {
            if (accountRepository.findByCode(seed.code()).isEmpty()) {
                accountRepository.save(new Account(seed.code(), seed.name(), seed.type(), seed.normalBalance(),
                        null, true));
                created++;
            }
        }
        if (created > 0) {
            log.info("Seeded {} Chart of Accounts rows", created);
        }
    }
}
