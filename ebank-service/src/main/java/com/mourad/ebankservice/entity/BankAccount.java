package com.mourad.ebankservice.entity;

import com.mourad.ebankservice.model.Customer;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Transient;
import lombok.*;

import java.math.BigDecimal;
import java.util.Date;

@Entity
@Getter @Setter @AllArgsConstructor @NoArgsConstructor @Builder
public class BankAccount {
    @Id
    private String id;
    private Date createdAt;
    @Column(precision = 19, scale = 2)
    private BigDecimal balance;
    private String type;
    private long customerId;
    @Transient
    private Customer customer;
}
