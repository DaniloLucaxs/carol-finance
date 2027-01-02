package com.carolfinance.usuario;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.*;
import org.springframework.security.crypto.password.*;
import org.springframework.security.web.SecurityFilterChain;

import static org.springframework.security.config.Customizer.withDefaults;

@Configuration
class Seguranca {
    @Bean
    SecurityFilterChain api(HttpSecurity http) throws Exception {
        return http.sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(a -> a.requestMatchers("/api/usuarios").hasRole("ADMIN")
                        .anyRequest().authenticated())
                // O cabeçalho exige preflight no navegador. A API não habilita CORS.
                .csrf(c -> c.ignoringRequestMatchers(r -> "1".equals(r.getHeader("X-Carol-API"))))
                .httpBasic(withDefaults()).build();
    }

    @Bean
    PasswordEncoder encoder() {
        return Pbkdf2PasswordEncoder.defaultsForSpringSecurity_v5_8();
    }

    @Bean
    UserDetailsService contas(JdbcTemplate jdbc, PasswordEncoder encoder,
                               @Value("${CAROL_SENHA_LOCAL:}") String senha) {
        String hashLocal = senha.isBlank() || senha.length() < 12 ? null : encoder.encode(senha);
        return login -> {
            if ("local".equals(login) && hashLocal != null) {
                return User.withUsername(login).password(hashLocal).roles("ADMIN").build();
            }
            return jdbc.query("SELECT senha_hash FROM usuarios WHERE login = ? AND senha_hash IS NOT NULL",
                    (rs, n) -> User.withUsername(login).password(rs.getString(1)).roles("USER").build(),
                    login).stream().findFirst().orElseThrow(() -> new UsernameNotFoundException("Conta inválida"));
        };
    }
}
