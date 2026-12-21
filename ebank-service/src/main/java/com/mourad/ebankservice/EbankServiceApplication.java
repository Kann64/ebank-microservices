package com.mourad.ebankservice;

import com.mourad.ebankservice.entity.BankAccount;
import com.mourad.ebankservice.repository.BankAccountRepository;
import com.mourad.ebankservice.service.EbankService;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.math.BigDecimal;
import java.math.RoundingMode;

@EnableFeignClients
@EnableScheduling
@SpringBootApplication
public class EbankServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(EbankServiceApplication.class, args);
    }


    @Bean
    CommandLineRunner commandLineRunner(EbankService ebankService, BankAccountRepository accountRepository){
        return args -> {
            if (accountRepository.count() > 0) {
                return;
            }
            for (int i=1; i<=3; i++)
                for (int j=0; j<5; j++){
                    ebankService.save(BankAccount.builder()
                            .type(Math.random()>0.5?"CURRENT_ACCOUNT":"SAVING_ACCOUNT")
                            .balance(BigDecimal.valueOf(10000+Math.random()*60000).setScale(2, RoundingMode.HALF_UP))
                            .customerId(i)
                            .build());

                }
        };
    }
}
