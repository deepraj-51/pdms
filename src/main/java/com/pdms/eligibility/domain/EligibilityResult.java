package com.pdms.eligibility.domain;

import java.util.List;

public record EligibilityResult(List<EligibilityReason> reasons) {
    public EligibilityResult {
        reasons = List.copyOf(reasons);
    }

    public boolean eligible() {
        return reasons.isEmpty();
    }
}
