package com.catc.queue;
import java.nio.file.Files;
import java.nio.file.Path;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
@SpringBootApplication
public class CatcQueueApplication {
  public static void main(String[] a){
    // Always keep the database in <backend folder>/data, whether the app is started from the backend folder
    // (mvn spring-boot:run) or from the folder above it (IntelliJ). Override with -Dcatc.db.dir=/some/folder.
    if (System.getProperty("catc.db.dir") == null) {
      Path base = !Files.exists(Path.of("pom.xml")) && Files.exists(Path.of("backend", "pom.xml")) ? Path.of("backend") : Path.of("");
      System.setProperty("catc.db.dir", base.resolve("data").toAbsolutePath().normalize().toString().replace('\\', '/'));
    }
    SpringApplication.run(CatcQueueApplication.class,a);
  }
}
