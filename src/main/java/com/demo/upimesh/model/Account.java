package com.demo.upimesh.model;

import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "accounts")   // "accounts" is not a reserved word in H2
public class Account {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(unique = true, nullable = false)
    private String vpa;              // e.g. pratap@demo

    @Column(nullable = false)
    private String holderName;       // e.g. Pratap

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal balance;      // BigDecimal = exact money, never double

    @Version
    private Long version;            // optimistic locking: blocks lost updates

    public Account() {}              // JPA needs this

    public Account(String vpa, String holderName, BigDecimal balance) {
        this.vpa = vpa;
        this.holderName = holderName;
        this.balance = balance;
    }

    public Long getId()              { return id; }
    public String getVpa()           { return vpa; }
    public String getHolderName()    { return holderName; }
    public BigDecimal getBalance()   { return balance; }
    public Long getVersion()         { return version; }
    public void setBalance(BigDecimal balance) { this.balance = balance; }
}
