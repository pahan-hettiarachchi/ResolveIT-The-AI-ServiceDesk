package com.resolveit;

import java.util.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
public class TicketController {
    private final JdbcTemplate db;
    private final AiClient ai;
    private static final String VIEW = """
        SELECT t.*, u.name AS reporter, a.name AS technician
        FROM tickets t JOIN users u ON t.created_by=u.id
        LEFT JOIN users a ON t.assigned_to=a.id
        """;

    public TicketController(JdbcTemplate db,AiClient ai) {
        this.db=db; this.ai=ai;
    }

    record Create(@NotBlank @Size(max=150) String title,
                  @NotBlank @Size(max=3000) String description,
                  @NotBlank String priority) {}
    record Assign(@NotNull Long technicianId) {}
    record Status(@NotBlank String status) {}
    record Category(@NotBlank String category) {}
    record Article(@NotBlank @Size(max=150) String title,
                   @NotBlank @Size(max=5000) String content) {}

    long id(Jwt jwt) { return Long.parseLong(jwt.getSubject()); }
    String role(Jwt jwt) { return jwt.getClaimAsString("role"); }

    void require(boolean condition) {
        if (!condition) throw new ResponseStatusException(
            HttpStatus.FORBIDDEN,"Access denied");
    }

    Map<String,Object> visible(long tid, Jwt jwt) {
        var rows=db.queryForList(VIEW+" WHERE t.id=?",tid);
        if (rows.isEmpty()) throw new ResponseStatusException(
            HttpStatus.NOT_FOUND,"Ticket not found");
        var t=rows.get(0);
        require(role(jwt).equals("ADMIN") ||
            (role(jwt).equals("EMPLOYEE") &&
                Objects.equals(t.get("created_by"),id(jwt))) ||
            (role(jwt).equals("TECHNICIAN") &&
                Objects.equals(t.get("assigned_to"),id(jwt))));
        return t;
    }

    void history(long tid, Jwt jwt, String action) {
        db.update("INSERT INTO ticket_history(ticket_id,actor_id,action) VALUES (?,?,?)",
            tid,id(jwt),action);
    }

    @GetMapping("/tickets")
    List<Map<String,Object>> tickets(@AuthenticationPrincipal Jwt jwt) {
        if (role(jwt).equals("ADMIN"))
            return db.queryForList(VIEW+" ORDER BY t.id DESC");
        String filter=role(jwt).equals("TECHNICIAN") ?
            "t.assigned_to" : "t.created_by";
        return db.queryForList(VIEW+" WHERE "+filter+"=? ORDER BY t.id DESC",
            id(jwt));
    }

    @PostMapping("/tickets")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    Map<String,Object> create(@AuthenticationPrincipal Jwt jwt,
                              @Valid @RequestBody Create r) {
        require(role(jwt).equals("EMPLOYEE"));
        int hours=switch(r.priority()) {
            case "LOW" -> 72;
            case "MEDIUM" -> 48;
            case "HIGH" -> 24;
            case "CRITICAL" -> 4;
            default -> throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,"Invalid priority");
        };
        var result=ai.classify(r.title()+" "+r.description());
        Long tid=db.queryForObject("""
            INSERT INTO tickets(title,description,category,priority,
                created_by,due_at)
            VALUES (?,?,?,?,?,now()+make_interval(hours => ?))
            RETURNING id
            """,Long.class,r.title(),r.description(),result.category(),
            r.priority(),id(jwt),hours);
        history(tid,jwt,"Created; category source: "+result.source());
        return visible(tid,jwt);
    }

    @GetMapping("/technicians")
    List<Map<String,Object>> technicians(@AuthenticationPrincipal Jwt jwt) {
        require(role(jwt).equals("ADMIN"));
        return db.queryForList("""
            SELECT id,name,email FROM users WHERE role='TECHNICIAN'
            ORDER BY name
            """);
    }

    @PatchMapping("/tickets/{tid}/assign")
    @Transactional
    Map<String,Object> assign(@PathVariable long tid,
        @AuthenticationPrincipal Jwt jwt,@Valid @RequestBody Assign r) {
        require(role(jwt).equals("ADMIN"));
        var ticket=visible(tid,jwt);
        if (!Set.of("OPEN","IN_PROGRESS").contains(ticket.get("status")))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Only active tickets can be assigned");
        if (db.queryForObject("""
            SELECT count(*) FROM users WHERE id=? AND role='TECHNICIAN'
            """,Long.class,r.technicianId()) == 0)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Invalid technician");
        db.update("UPDATE tickets SET assigned_to=? WHERE id=?",
            r.technicianId(),tid);
        history(tid,jwt,"Assigned to technician "+r.technicianId());
        return visible(tid,jwt);
    }

    @PatchMapping("/tickets/{tid}/status")
    @Transactional
    Map<String,Object> changeStatus(@PathVariable long tid,
        @AuthenticationPrincipal Jwt jwt,@Valid @RequestBody Status r) {
        var t=visible(tid,jwt);
        String before=(String)t.get("status");
        boolean staff=!role(jwt).equals("EMPLOYEE");
        boolean allowed=(staff && before.equals("OPEN") &&
                r.status().equals("IN_PROGRESS") && t.get("assigned_to")!=null)
            || (staff && before.equals("IN_PROGRESS") &&
                r.status().equals("RESOLVED"))
            || (!staff && before.equals("RESOLVED") &&
                r.status().equals("CLOSED"));
        if (!allowed) throw new ResponseStatusException(
            HttpStatus.BAD_REQUEST,"Invalid status transition");
        db.update("""
            UPDATE tickets SET status=?, resolved_at=
                CASE WHEN ?='RESOLVED' THEN now() ELSE resolved_at END
            WHERE id=?
            """,r.status(),r.status(),tid);
        history(tid,jwt,before+" -> "+r.status());
        return visible(tid,jwt);
    }

    @PatchMapping("/tickets/{tid}/category")
    @Transactional
    Map<String,Object> categorize(@PathVariable long tid,
        @AuthenticationPrincipal Jwt jwt,@Valid @RequestBody Category r) {
        require(!role(jwt).equals("EMPLOYEE"));
        visible(tid,jwt);
        if (!Set.of("NETWORK","HARDWARE","SOFTWARE","ACCESS","SECURITY",
            "OTHER").contains(r.category()))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Invalid category");
        db.update("UPDATE tickets SET category=? WHERE id=?",r.category(),tid);
        history(tid,jwt,"Category reviewed: "+r.category());
        return visible(tid,jwt);
    }

    @GetMapping("/tickets/{tid}/history")
    List<Map<String,Object>> historyList(@PathVariable long tid,
        @AuthenticationPrincipal Jwt jwt) {
        visible(tid,jwt);
        return db.queryForList("""
            SELECT h.action,h.created_at,u.name AS actor
            FROM ticket_history h JOIN users u ON h.actor_id=u.id
            WHERE h.ticket_id=? ORDER BY h.id DESC
            """,tid);
    }

    @GetMapping("/articles")
    List<Map<String,Object>> articles() {
        return db.queryForList("SELECT * FROM articles ORDER BY title");
    }

    @PostMapping("/articles")
    @ResponseStatus(HttpStatus.CREATED)
    Map<String,String> addArticle(@AuthenticationPrincipal Jwt jwt,
        @Valid @RequestBody Article r) {
        require(role(jwt).equals("ADMIN"));
        try {
            db.update("INSERT INTO articles(title,content) VALUES (?,?)",
                r.title(),r.content());
        } catch (org.springframework.dao.DuplicateKeyException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Title exists");
        }
        return Map.of("message","Article created");
    }
}
