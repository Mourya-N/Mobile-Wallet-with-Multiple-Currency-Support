package com.novapay.exchange.repository;

import com.novapay.exchange.entity.ExchangeConversion;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface ExchangeConversionRepository extends JpaRepository<ExchangeConversion, UUID> {
}
