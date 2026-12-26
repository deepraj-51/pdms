package com.pdms;

import org.springframework.jdbc.core.JdbcTemplate;
import java.util.UUID;

public final class ProfileFixture {
    private ProfileFixture() {}

    public static long student(JdbcTemplate db, long user) {
        String key = UUID.randomUUID().toString();
        long branch = db.queryForObject("insert into branches(code,name) values (upper(?),?) returning id",
                Long.class, key.substring(0, 12), key);
        db.update("""
                insert into students(user_id,roll_no,full_name,branch_id,batch_year,cgpa)
                values (?,?,'Invitation Test',?,2028,8.5)
                """, user, key, branch);
        return branch;
    }

    public static void remove(JdbcTemplate db, long user, Long branch) {
        if (branch == null) return;
        db.update("delete from students where user_id=? and branch_id=?", user, branch);
        db.update("delete from branches where id=?", branch);
    }
}
