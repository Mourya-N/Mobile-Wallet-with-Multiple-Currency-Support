package com.novapay.admin;

import com.novapay.common.exception.BusinessException;
import com.novapay.common.exception.ErrorCode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

@Service
public class SystemConfigService {

    private final SystemConfigRepository repository;

    public SystemConfigService(SystemConfigRepository repository) {
        this.repository = repository;
    }

    public BigDecimal getDecimal(String key, BigDecimal defaultValue) {
        return repository.findById(key)
                .map(c -> new BigDecimal(c.getConfigValue()))
                .orElse(defaultValue);
    }

    public long getLong(String key, long defaultValue) {
        return repository.findById(key)
                .map(c -> Long.parseLong(c.getConfigValue()))
                .orElse(defaultValue);
    }

    public List<SystemConfig> findAll() {
        return repository.findAll();
    }

    @Transactional
    public SystemConfig update(String key, String value) {
        SystemConfig cfg = repository.findById(key)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "Config key not found: " + key));
        cfg.setConfigValue(value);
        return repository.save(cfg);
    }
}
