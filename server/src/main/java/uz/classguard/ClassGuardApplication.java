package uz.classguard;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Start class and composition root of the ClassGuard server. It is not a module (D-112).
 */
@SpringBootApplication
public class ClassGuardApplication {

    public static void main(String[] args) {
        SpringApplication.run(ClassGuardApplication.class, args);
    }
}
