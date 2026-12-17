package com.paiva15dev.ledger.account;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "accounts")
public class Account {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, length = 120)
    private String owner;

    @Column(nullable = false)
    private long balance;

    @Column(name = "allow_negative", nullable = false)
    private boolean allowNegative;

    protected Account() {
    }

    public Account(String owner, boolean allowNegative) {
        this.owner = owner;
        this.allowNegative = allowNegative;
    }

    /** Valor em centavos: positivo credita, negativo debita. */
    public void apply(long amount) {
        long newBalance = Math.addExact(balance, amount);
        if (!allowNegative && newBalance < 0) {
            throw new IllegalStateException("Saldo insuficiente");
        }
        balance = newBalance;
    }

    public UUID getId() { return id; }
    public String getOwner() { return owner; }
    public long getBalance() { return balance; }
    public boolean isAllowNegative() { return allowNegative; }
}
