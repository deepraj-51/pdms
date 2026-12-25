package com.pdms.branch.service;

import com.pdms.audit.repository.AuditLogRepository;
import com.pdms.branch.dto.*;
import com.pdms.branch.entity.Branch;
import com.pdms.branch.repository.BranchRepository;
import com.pdms.common.dto.PageResponse;
import com.pdms.common.exception.ConflictException;
import com.pdms.common.exception.ResourceNotFoundException;
import com.pdms.common.security.CurrentUserService;
import jakarta.persistence.EntityManager;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Map;

@Service
@Transactional(readOnly = true)
public class BranchService {
    private final BranchRepository branches;
    private final CurrentUserService currentUser;
    private final AuditLogRepository audit;
    private final ObjectMapper mapper;
    private final EntityManager entities;

    public BranchService(BranchRepository branches, CurrentUserService currentUser, AuditLogRepository audit,
                         ObjectMapper mapper, EntityManager entities) {
        this.branches = branches;
        this.currentUser = currentUser;
        this.audit = audit;
        this.mapper = mapper;
        this.entities = entities;
    }

    @Transactional
    public BranchResponse create(BranchRequest request) {
        if (branches.existsByCode(request.code())) {
            throw new ConflictException("Branch code already exists");
        }
        var branch = branches.save(Branch.create(request.code(), request.name()));
        return recordChange(branch, null, "BRANCH_CREATED");
    }

    public BranchResponse get(Long id) {
        return branches.findById(id).map(BranchResponse::from)
                .orElseThrow(() -> new ResourceNotFoundException("Branch not found"));
    }

    public List<BranchResponse.Option> options() {
        return branches.findByActiveTrueOrderByNameAscCodeAsc().stream()
                .map(b -> new BranchResponse.Option(b.getCode(), b.getName())).toList();
    }

    public PageResponse<BranchResponse> list(BranchSearchRequest request) {
        Specification<Branch> filters = Specification.unrestricted();
        if (request.active() != null) {
            filters = filters.and((root, query, cb) -> cb.equal(root.get("active"), request.active()));
        }
        if (request.search() != null) {
            String term = request.search();
            filters = filters.and((root, query, cb) -> cb.or(
                    cb.gt(cb.locate(cb.lower(root.get("code")), term), 0),
                    cb.gt(cb.locate(cb.lower(root.get("name")), term), 0)));
        }
        var sort = Sort.by(Sort.Direction.fromString(request.direction()), request.sortBy());
        if (!request.sortBy().equals("id")) {
            sort = sort.and(Sort.by("id"));
        }
        var page = branches.findAll(filters, PageRequest.of(request.page(), request.size(), sort));
        return PageResponse.from(page.map(BranchResponse::from));
    }

    @Transactional
    public BranchResponse rename(Long id, BranchRequest.Rename request) {
        var branch = lock(id);
        var previous = BranchResponse.from(branch);
        if (previous.name().equals(request.name())) {
            return previous;
        }
        branch.rename(request.name());
        return recordChange(branch, previous, "BRANCH_UPDATED");
    }

    @Transactional
    public BranchResponse changeStatus(Long id, boolean active) {
        var branch = lock(id);
        var previous = BranchResponse.from(branch);
        if (previous.active() == active) {
            return previous;
        }
        branch.changeStatus(active);
        return recordChange(branch, previous, active ? "BRANCH_ACTIVATED" : "BRANCH_DEACTIVATED");
    }

    private Branch lock(Long id) {
        return branches.findForUpdateById(id).orElseThrow(() -> new ResourceNotFoundException("Branch not found"));
    }

    private BranchResponse recordChange(Branch branch, BranchResponse previous, String action) {
        entities.flush();
        entities.refresh(branch); // Include database-generated timestamps in both snapshots and responses.
        var updated = BranchResponse.from(branch);
        var details = previous == null ? Map.of("updated", updated) : Map.of("previous", previous, "updated", updated);
        audit.branchChange(currentUser.getCurrentUserId(), branch.getId(), action, mapper.writeValueAsString(details));
        return updated;
    }
}
