package com.resolveit;

import java.time.Instant;
import java.nio.charset.StandardCharsets;
import java.util.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final JdbcTemplate db;
    private final PasswordEncoder passwords;
    private final JwtEncoder encoder;

    public AuthController(JdbcTemplate db, PasswordEncoder passwords,
                          JwtEncoder encoder) {
        this.db = db;
        this.passwords = passwords;
        this.encoder = encoder;
    }

    record Login(@NotBlank @Email String email, @NotBlank String password) {}
    record Register(@NotBlank @Size(max=100) String name,
                    @NotBlank @Email @Size(max=150) String email,
                    @NotBlank @Size(min=12,max=72) String password) {}

    @Bean
    CommandLineRunner seed(@Value("${app.demo.password}") String password) {
        return args -> {
            if (password.length() < 12 ||
                password.getBytes(StandardCharsets.UTF_8).length > 72)
                throw new IllegalArgumentException("Demo password: 12-72 bytes");
            for (String role : List.of("ADMIN","TECHNICIAN","EMPLOYEE")) {
                db.update("""
                    INSERT INTO users(name,email,password_hash,role)
                    VALUES (?,?,?,?) ON CONFLICT (email) DO NOTHING
                    """, role, role.toLowerCase(Locale.ROOT)+"@resolveit.local",
                    passwords.encode(password), role);
            }
        };
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    Map<String,String> register(@Valid @RequestBody Register r) {
        if (r.password().getBytes(StandardCharsets.UTF_8).length > 72)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Password too long");
        try {
            db.update("""
                INSERT INTO users(name,email,password_hash,role)
                VALUES (?,?,?,'EMPLOYEE')
                """, r.name().trim(), r.email().trim().toLowerCase(Locale.ROOT),
                passwords.encode(r.password()));
        } catch (DuplicateKeyException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Email exists");
        }
        return Map.of("message","Account created");
    }

    @PostMapping("/login")
    Map<String,Object> login(@Valid @RequestBody Login r) {
        var rows = db.queryForList("SELECT * FROM users WHERE email=?",
            r.email().trim().toLowerCase(Locale.ROOT));
        if (rows.isEmpty() ||
            r.password().getBytes(StandardCharsets.UTF_8).length > 72 ||
            !passwords.matches(r.password(), (String)rows.get(0).get("password_hash")))
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                "Invalid credentials");
        var user = rows.get(0);
        var claims = JwtClaimsSet.builder().issuer("resolveit")
            .subject(user.get("id").toString()).issuedAt(Instant.now())
            .expiresAt(Instant.now().plusSeconds(3600))
            .claim("role",user.get("role")).build();
        var header = JwsHeader.with(MacAlgorithm.HS256).build();
        var token = encoder.encode(JwtEncoderParameters.from(header,claims));
        return Map.of("token",token.getTokenValue(),"name",user.get("name"),
            "role",user.get("role"),"id",user.get("id"));
    }
}
