# Branch Management verification

Import [the collection](PDMS-Branches.postman_collection.json) and set local adminToken, studentToken and recruiterToken values from login responses without the Bearer prefix. Use the server root for baseUrl (default http://localhost:8080). Avoid environment overrides. Run all 22 requests in order once per test. The first generates a unique code and captures the ID. Each completed run leaves one inactive test branch and five audit entries.

## Check the database

Replace 123 with the collection variable branchId. Run this read-only query in the development database.

```sql
SELECT b.code, b.active, a.user_id, a.action, a.created_at,
       a.details->'previous' AS previous_state,
       a.details->'updated' AS updated_state
FROM branches b
JOIN audit_logs a ON a.entity_type = 'BRANCH' AND a.entity_id = b.id
WHERE b.id = 123
ORDER BY a.id;
```

Expect BRANCH_CREATED, BRANCH_UPDATED, BRANCH_DEACTIVATED, BRANCH_ACTIVATED and BRANCH_DEACTIVATED in order. The repeated deactivation and rejected requests contribute no entries. The final active flag is false. Check the before and after names on the second row.

## React integration

Use GET /api/v1/branches/options for authenticated dropdowns. It returns code and name for active branches. When editing a student or drive, retain any already assigned inactive codes in the current selection. Removing an inactive assignment prevents adding it back until reactivation. Existing eligibility and reporting continue to use branch IDs.

Administrators can use GET /api/v1/branches with page (default 0), size (default 20, maximum 100), search (literal substring of code or name), active, sortBy (code, name, id, active, createdAt or updatedAt) and direction (asc or desc). Default order is ascending code. Omit active to include both states.

POST /api/v1/branches takes code and name. PUT /api/v1/branches/{id} accepts name only. PUT /api/v1/branches/{id}/status expects a JSON boolean in active. Inactive codes remain reserved. New assignments to inactive branches return 409. CSV imports report a branchCode error for the affected row.
