package com.novapay.exchange.repository;

import com.novapay.exchange.entity.ExchangeQuote;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface ExchangeQuoteRepository extends JpaRepository<ExchangeQuote, UUID> {
}
