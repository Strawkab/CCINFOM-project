package com.roadhazard.model;

import java.time.LocalDate;

public class BridgeCheck
{
    private String checkNo;
    private String roadNo;
    private String checkBy;
    private String notes;
    private int revNo;
    private LocalDate checkDt;
    private ConditionStatus jc;
    private ConditionStatus bc;

    public enum ConditionStatus
    {
        Concern, NoConcern, Unknown
    }

    public BridgeCheck()
    {
        this.revNo = 1;
    }

    public BridgeCheck(String checkNo, String roadNo, LocalDate checkDt, String checkBy,
                       ConditionStatus jc, ConditionStatus bc, String notes)
    {
        this.checkNo = checkNo;
        this.roadNo = roadNo;
        this.checkDt = checkDt;
        this.checkBy = checkBy;
        this.jc = jc;
        this.bc = bc;
        this.notes = notes;
        this.revNo = 1;
    }

    public boolean validateBridgeCheckRules() 
    {
        if (checkNo == null || roadNo == null || checkDt == null || checkBy == null || jc == null || bc == null || 
            checkNo.trim().isEmpty() || roadNo.trim().isEmpty() || checkBy.trim().isEmpty() || notes == null || 
            notes.trim().isEmpty()) 
            return false;

        if (checkDt.isAfter(LocalDate.now())) 
            return false;

        return true;
    }

    public void setCheckNo(String checkNo) 
    {
        this.checkNo = checkNo;
    }

    public void setRoadNo(String roadNo) 
    {
        this.roadNo = roadNo;
    }
    
    public void setCheckDt(LocalDate checkDt) 
    {
        this.checkDt = checkDt;
    }

    public void setCheckBy(String checkBy) 
    {
        this.checkBy = checkBy;
    }

    public void setJointCon(ConditionStatus jc) 
    {
        this.jc = jc;
    }
    
    public void setBearCon(ConditionStatus bc) 
    {
        this.bc = bc;
    }

    public void setNotes(String notes) 
    {
        this.notes = notes;
    }

    public void setRevNo(int revNo) 
    {
        this.revNo = revNo;
    }

    public String getCheckNo() 
    {
        return checkNo;
    }

    public String getRoadNo() 
    {
        return roadNo;
    }

    public LocalDate getCheckDt() 
    {
        return checkDt;
    }

    public String getCheckBy() 
    {
        return checkBy;
    }

    public ConditionStatus getJointCon() 
    {
        return jc;
    }

    public ConditionStatus getBearCon() 
    {
        return bc;
    }

    public String getNotes() 
    {
        return notes;
    }

    public int getRevNo() 
    {
        return revNo;
    }

    @Override
    public String toString() 
    {
        return "BridgeCheck [checkNo=" + checkNo + ", roadNo=" + roadNo + ", checkDt=" + checkDt
               + ", checkBy=" + checkBy + ", jointCon=" + jc + ", bearCon=" + bc + "]";
    }
}