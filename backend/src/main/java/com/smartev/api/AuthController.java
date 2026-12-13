package com.smartev.api;

import io.jsonwebtoken.Jwts;
import java.time.Instant;
import java.util.Map;
import java.util.regex.Pattern;
import javax.crypto.SecretKey;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final JdbcTemplate db; private final PasswordEncoder bcrypt; private final SecretKey key;
    private static final Pattern USERNAME=Pattern.compile("(?:[A-Za-z0-9_.]{3,30}|[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,})");
    public AuthController(JdbcTemplate db, PasswordEncoder bcrypt, SecretKey key){this.db=db;this.bcrypt=bcrypt;this.key=key;}
    public record Login(String username,String password,String role){}
    public record Register(String username,String password,String fullName){}
    @PostMapping("/login") public Map<String,Object> login(@RequestBody Login in){
        if(in.username()==null||in.password()==null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Username and password are required.");
        var rows=db.query("SELECT id,username,password_hash,full_name,role FROM users WHERE username=?",(r,n)->Map.<String,Object>of("id",r.getInt("id"),"username",r.getString("username"),"hash",r.getString("password_hash"),"fullName",r.getString("full_name"),"role",r.getString("role")),in.username());
        if(rows.isEmpty()) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Invalid credentials.");
        var u=rows.get(0); String role=(String)u.get("role"), hash=(String)u.get("hash");
        if(in.role()!=null&&!role.equalsIgnoreCase(in.role())) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Invalid credentials for the selected role.");
        boolean valid=hash.matches("(?i)[0-9a-f]{64}")?sha256(in.password()).equalsIgnoreCase(hash):bcrypt.matches(in.password(),hash);
        if(!valid) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Invalid credentials.");
        if(hash.matches("(?i)[0-9a-f]{64}")) db.update("UPDATE users SET password_hash=? WHERE id=?",bcrypt.encode(in.password()),u.get("id"));
        Instant now=Instant.now(); String token=Jwts.builder().subject((String)u.get("username")).claim("uid",u.get("id").toString()).claim("role",role).issuedAt(java.util.Date.from(now)).expiration(java.util.Date.from(now.plusSeconds(43200))).signWith(key).compact();
        return Map.of("token",token,"user",Map.of("id",u.get("id"),"username",u.get("username"),"fullName",u.get("fullName"),"role",role));
    }
    @PostMapping("/register") @ResponseStatus(HttpStatus.CREATED) public Map<String,Object> register(@RequestBody Register in){
        if(in.username()==null||in.username().length()>50||!USERNAME.matcher(in.username()).matches()||in.fullName()==null||in.fullName().isBlank()||in.password()==null||in.password().length()<6) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Enter your name, a username (3–30 letters, numbers, dots or underscores) or email address (up to 50 characters), and a password of at least 6 characters.");
        try { db.update("INSERT INTO users(username,password_hash,full_name,role) VALUES(?,?,?,'USER')",in.username(),bcrypt.encode(in.password()),in.fullName().trim()); }
        catch(org.springframework.dao.DuplicateKeyException ex){throw new ResponseStatusException(HttpStatus.CONFLICT,"That username is already taken.");}
        return Map.of("message","Account created. You can now sign in.");
    }
    private static String sha256(String s){try{return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(s.getBytes(java.nio.charset.StandardCharsets.UTF_8)));}catch(Exception e){throw new IllegalStateException(e);}}
}
