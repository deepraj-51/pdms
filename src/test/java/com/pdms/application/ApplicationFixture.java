package com.pdms.application;

import com.pdms.auth.service.JwtService;
import com.pdms.user.entity.Role;
import com.pdms.user.entity.User;
import com.pdms.user.repository.UserRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;

import org.springframework.beans.factory.annotation.Autowired;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;

import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.UUID;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;

abstract class ApplicationFixture {
    static final String MINE = "/api/v1/students/me/applications";
    static final String APP = "/api/v1/applications/";
    static final String AUTH = "Authorization";
    User account;
    long drive;
    String path;
    final String key = UUID.randomUUID().toString();
    final String code = "E" + key.substring(0, 8).toUpperCase(Locale.ROOT);
    @Autowired JdbcTemplate db;
    @Autowired UserRepository users;
    @Autowired JwtService jwt;
    @Autowired EntityManager entities;
    MockMvc mvc;
    User admin;
    String adminToken;
    String studentToken;
    long student;
    long branch;
    long company;

    User user(Role role) {
        return users.saveAndFlush(User.createInvitedUser(UUID.randomUUID() + "@example.invalid", role));
    }

    String token(User user) {
        return "Bearer " + jwt.generateToken(new TestingAuthenticationToken(
                user.getEmail(), null, "ROLE_" + user.getRole().name()));
    }

    @BeforeEach
    void setUp(@Autowired WebApplicationContext context) {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        admin = user(Role.TPO_ADMIN);
        adminToken = token(admin);
        account = user(Role.STUDENT);
        studentToken = token(account);
        company = db.queryForObject("INSERT INTO companies(name) VALUES (?) RETURNING id", Long.class, "Lab" + key);
        branch = db.queryForObject("INSERT INTO branches(code,name) VALUES (?, 'Test') RETURNING id", Long.class, code);
        student = db.queryForObject("""
                INSERT INTO students(user_id,roll_no,full_name,branch_id,batch_year,cgpa,backlogs,
                                     is_verified,verified_by_user_id,verified_at)
                VALUES (?,?,'Sharma, Rahul',?,2028,7.50,1,true,?,now()) RETURNING id
                """, Long.class, account.getId(), "=" + key, branch, admin.getId());
        drive = drive("Developer", "OPEN", "9");
        path = "/api/v1/drives/" + drive + "/applications";
    }

    long drive(String title, String status, String ctc) {
        Long id = db.queryForObject("""
                INSERT INTO drives(company_id,job_role,drive_type,ctc_lpa,batch_year,min_cgpa,max_backlogs,
                                   apply_2n_minus_1_rule,deadline,status,created_by_user_id,published_at)
                VALUES (?,?, 'FULL_TIME',?,2028,7.50,1,true,now()+interval '1 day',?,?,
                        CASE WHEN ? THEN now() END) RETURNING id
                """, Long.class, company, title, new BigDecimal(ctc), status, admin.getId(),
                !status.equals("DRAFT") && !status.equals("CANCELLED"));
        db.update("INSERT INTO drive_branches(drive_id,branch_id) VALUES (?,?)", id, branch);
        return id;
    }
}
