package com.erp.api.modules.hr;

import com.erp.api.modules.workflow.WorkflowListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Component
public class HrTimeLeaveWorkflowListener implements WorkflowListener {
    private final LeaveRequestRepository requestsRepo;
    private final LeaveEntryRepository entriesRepo;
    private final HrTimeProcessor processor;

    public HrTimeLeaveWorkflowListener(
            LeaveRequestRepository requestsRepo,
            LeaveEntryRepository entriesRepo,
            HrTimeProcessor processor
    ) {
        this.requestsRepo = requestsRepo;
        this.entriesRepo = entriesRepo;
        this.processor = processor;
    }

    @Override
    public String documentType() {
        return "LEAVE";
    }

    @Override
    @Transactional
    public void onCompleted(long documentId, String outcome) {
        LeaveRequest r = requestsRepo.findById(documentId).orElse(null);
        if (r == null || r.getStatus() != LeaveRequestStatus.Submitted) return;
        r.setDecidedAt(Instant.now());
        if (!"Approved".equals(outcome)) {
            r.setStatus(LeaveRequestStatus.Rejected);
            requestsRepo.save(r);
            return;
        }
        r.setStatus(LeaveRequestStatus.Approved);
        requestsRepo.save(r);
        if (!entriesRepo.existsByLeaveRequestIdAndKind(r.getId(), LeaveEntryKind.Taken)) {
            LeaveEntry e = new LeaveEntry();
            e.setEmployeeId(r.getEmployeeId());
            e.setLeaveTypeId(r.getLeaveTypeId());
            e.setDate(r.getStartDate());
            e.setKind(LeaveEntryKind.Taken);
            e.setDays(r.getDays().negate());
            e.setLeaveRequestId(r.getId());
            e.setReference(r.getNumber());
            entriesRepo.save(e);
        }
        processor.process(List.of(r.getEmployeeId()), r.getStartDate(), r.getEndDate());
    }
}
