package com.urlshortener;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.kafka.annotation.EnableKafka;
import org.springframework.scheduling.annotation.EnableAsync;

@SpringBootApplication
@EnableCaching
@EnableAsync
@EnableKafka
public class DistributedUrlShortenerApplication {

    public static void main(String[] args) {
        SpringApplication.run(DistributedUrlShortenerApplication.class, args);
    }

}
