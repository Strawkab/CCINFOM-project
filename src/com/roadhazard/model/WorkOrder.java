package com.roadhazard.model;

import java.time.LocalDate;

public class WorkOrder
{
    private String workNo;
    private String hazardNo;
    private String contNo;
    private String scope;
    private String verifyBy;
    private String remarks;
    private int revNo;
    private LocalDate issueDt;
    private LocalDate targetDt;
    private LocalDate finishDt;
    private workStatus ws;

    public enum workStatus
    {
        Assigned, Cancelled, Completed, InProgress
    }

    public WorkOrder()
    {
        this.ws = workStatus.Assigned;
        this.revNo = 1;
    }

    public WorkOrder(String workNo, String hazardNo, String contNo, LocalDate issueDt, LocalDate targetDt, String scope)
    {
        this.workNo = workNo;
        this.hazardNo = hazardNo;
        this.contNo = contNo;
        this.issueDt = issueDt;
        this.targetDt = targetDt;
        this.scope = scope;
        this.ws = workStatus.Assigned;
        this.revNo = 1;
    }

    public boolean validateBasicRules() 
    {
        if (workNo == null || hazardNo == null || contNo == null || issueDt == null || targetDt == null || scope == null || 
            workNo.trim().isEmpty() || hazardNo.trim().isEmpty() || contNo.trim().isEmpty() || scope.trim().isEmpty()) 
            return false;
        
        if (targetDt.isBefore(issueDt)) 
            return false;
        
        return true;
    }

    public boolean validateCompletion(LocalDate assessmentDateHazard) 
    {
        if (ws != workStatus.Completed) 
            return false;

        if (verifyBy == null || verifyBy.trim().isEmpty() || finishDt == null) 
            return false;

        if (finishDt.isBefore(issueDt)) 
            return false;

        if (assessmentDateHazard != null && finishDt.isBefore(assessmentDateHazard)) 
            return false;

        return true;
    }

    public boolean validateCancellation() 
    {
        if (ws != workStatus.Cancelled) 
            return false;

        if (remarks == null || remarks.trim().isEmpty()) 
            return false;

        return true;
    }

    public void setWorkNo(String workNo) 
    { 
        this.workNo = workNo; 
    }

    public void setHazardNo(String hazardNo) 
    { 
        this.hazardNo = hazardNo; 
    }

    public void setContNo(String contNo) 
    { 
        this.contNo = contNo; 
    }

    public void setIssueDt(LocalDate issueDt) 
    { 
        this.issueDt = issueDt; 
    }

    public void setTargetDt(LocalDate targetDt) 
    { 
        this.targetDt = targetDt; 
    }

    public void setScope(String scope) 
    { 
        this.scope = scope; 
    }

    public void setStatus(workStatus ws) 
    { 
        this.ws = ws; 
    }
    
    public void setFinishDt(LocalDate finishDt) 
    { 
        this.finishDt = finishDt; 
    }
    
    public void setVerifyBy(String verifyBy) 
    { 
        this.verifyBy = verifyBy; 
    }

    public void setRevNo(int revNo) 
    { 
        this.revNo = revNo; 
    }

    public String getWorkNo() 
    { 
        return workNo; 
    }

    public String getHazardNo() 
    { 
        return hazardNo; 
    }

    public String getContNo() 
    { 
        return contNo; 
    }

    public LocalDate getIssueDt() 
    { 
        return issueDt; 
    }

    public LocalDate getTargetDt() 
    {
        return targetDt; 
    }

    public String getScope() 
    { 
        return scope; 
    }

    public workStatus getStatus() 
    { 
        return ws; 
    }

    public LocalDate getFinishDt() 
    { 
        return finishDt; 
    }

    public String getVerifyBy() 
    { 
        return verifyBy; 
    }

    public String getRemarks() 
    {
        return remarks; 
    }

    public void setRemarks(String remarks) 
    { 
        this.remarks = remarks; 
    }

    public int getRevNo() 
    { 
        return revNo; 
    }

    @Override
    public String toString()
    {
        return "WorkOrder [workNo=" + workNo + ", hazardNo=" + hazardNo
               + ", contNo=" + contNo + ", status=" + ws + ", issueDt=" 
               + issueDt + ", targetDt=" + targetDt + "]";
    }
}