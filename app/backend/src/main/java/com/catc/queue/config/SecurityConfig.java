package com.catc.queue.config;

import com.catc.queue.repository.AccountRepository;
import java.util.Arrays;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration
public class SecurityConfig {

  @Bean
  PasswordEncoder encoder() {
    return new BCryptPasswordEncoder();
  }

  /** Login works with email, Student ID or Employee ID. The principal name is the account id. */
  @Bean
  UserDetailsService users(AccountRepository r) {
    return ident -> r.findAllByIdent(ident.trim()).stream().findFirst()
        .filter(a -> a.pw != null)
        .map(a -> User.withUsername(a.id).password(a.pw).roles(a.role.toUpperCase()).build())
        .orElseThrow(() -> new UsernameNotFoundException(ident));
  }

  /** Browser origins allowed to call the API: catc.cors.origins in application.properties. */
  @Bean
  CorsConfigurationSource cors(@Value("${catc.cors.origins}") String[] origins) {
    CorsConfiguration c = new CorsConfiguration();
    c.setAllowedOrigins(Arrays.stream(origins).map(String::trim).filter(s -> !s.isEmpty()).toList());
    c.setAllowedMethods(Arrays.asList("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
    c.setAllowedHeaders(Arrays.asList("Authorization", "Content-Type"));
    UrlBasedCorsConfigurationSource s = new UrlBasedCorsConfigurationSource();
    s.registerCorsConfiguration("/api/**", c);
    return s;
  }

  @Bean
  SecurityFilterChain chain(HttpSecurity h, @Qualifier("cors") CorsConfigurationSource cors) throws Exception {
    h.cors(c -> c.configurationSource(cors))
     .csrf(c -> c.disable())                                           // stateless Basic-auth API, no cookies
     .headers(x -> x.frameOptions(f -> f.sameOrigin()))                // the H2 console needs same-origin frames
     .authorizeHttpRequests(a -> a
         .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
         .requestMatchers("/h2-console/**").permitAll()                // only exists when spring.h2.console.enabled=true
         .requestMatchers(HttpMethod.POST, "/api/auth/register").permitAll()
         .anyRequest().authenticated())
     .httpBasic(b -> b.authenticationEntryPoint((rq, rs, e) -> rs.sendError(401)));
    return h.build();
  }
}
