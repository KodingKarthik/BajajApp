package com.example.demo;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.http.MediaType;
import org.springframework.util.StringUtils;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

@SpringBootApplication
public class App implements CommandLineRunner {

    private final WebClient http;
    private final SolutionRepo repo;

    @Value("${app.name}")  private String name;
    @Value("${app.regNo}") private String regNo;
    @Value("${app.email}") private String email;

    @Value("${bfhl.base}")     private String base;
    @Value("${bfhl.generate}") private String generatePath;
    @Value("${bfhl.submit}")   private String submitPath;

    public App(WebClient http, SolutionRepo repo) {
        this.http = http;
        this.repo = repo;
    }

    public static void main(String[] args) {
        SpringApplication.run(App.class, args);
    }

    @Override
    public void run(String... args) {
        System.out.println("== BFHL Q2 (JAVA) ==");

        var req = new GenerateWebhookRequest(name, regNo, email);

        // 1. Call generateWebhook
        GenerateWebhookResponse gw = http.post()
            .uri(base + generatePath)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(req)
            .retrieve()
            .bodyToMono(GenerateWebhookResponse.class)
            .onErrorResume(e -> { 
                System.err.println("GenerateWebhook error: " + e); 
                return Mono.empty(); 
            })
            .block();

        if (gw == null || !StringUtils.hasText(gw.accessToken())) {
            throw new IllegalStateException("Failed to obtain accessToken/webhook");
        }

        System.out.println("Got webhook: " + gw.webhook());
        System.out.println("Got accessToken: " + gw.accessToken());

        // 2. Always solve Q2
        String qType = "Q2";
        String finalSql = solveQuestion2();

        // 3. Save locally
        repo.save(new Solution(regNo, qType, finalSql));
        System.out.println("Stored query for " + qType + ": " + finalSql);

        // 4. Submit query
        String submitUrl = StringUtils.hasText(gw.webhook()) ? gw.webhook() : (base + submitPath);
        SubmitResponse sr = http.post()
            .uri(submitUrl)
            .header("Authorization", gw.accessToken())
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(new SubmitRequest(finalSql))
            .retrieve()
            .bodyToMono(SubmitResponse.class)
            .onErrorResume(e -> { 
                System.err.println("Submit error: " + e); 
                return Mono.empty(); 
            })
            .block();

        System.out.println("Submit response: " + (sr == null ? "null" : sr));
    }

    // ✅ Your final SQL for Q2
    private String solveQuestion2() {
        return """
            SELECT e1.EMP_ID,
                   e1.FIRST_NAME,
                   e1.LAST_NAME,
                   d.DEPARTMENT_NAME,
                   COUNT(e2.EMP_ID) AS YOUNGER_EMPLOYEES_COUNT
            FROM EMPLOYEE e1
            JOIN DEPARTMENT d 
              ON e1.DEPARTMENT = d.DEPARTMENT_ID
            LEFT JOIN EMPLOYEE e2
              ON e1.DEPARTMENT = e2.DEPARTMENT
             AND e2.DOB > e1.DOB
            GROUP BY e1.EMP_ID, e1.FIRST_NAME, e1.LAST_NAME, d.DEPARTMENT_NAME
            ORDER BY e1.EMP_ID DESC
            """;
    }
}
