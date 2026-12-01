package com.roadhazard.model;

import java.math.BigDecimal;

public class Road
{
    private String roadNo;
    private String roadName;
    private String brgyCode;
    private String brgyName;
    private String landmark;
    private int revNo;
    private assetType at;
    private surfaceType st;
    private Integer lanes;
    private BigDecimal spanm;
    private bridgeMaterial bridgemt;
    
    public enum assetType
    {
        Bridge, Roadway
    }

    public enum surfaceType
    {
        Asphalt, Concrete, Gravel
    }

    public enum bridgeMaterial
    {
        Composite, Concrete, Steel
    }

    public Road()
    {
        this.revNo = 1;
    }

    public Road(String roadNo, String roadName, String brgyCode, String brgyName, String landmark, assetType at)
    {
        this.roadNo = roadNo;
        this.roadName = roadName;
        this.brgyCode = brgyCode;
        this.brgyName = brgyName;
        this.landmark = landmark;
        this.at = at;
        this.revNo = 1;
    }

    public boolean validateAssetRules() 
    {
        if (roadNo == null || brgyCode == null || landmark == null || roadName == null || brgyName == null || at == null || roadNo.trim().isEmpty() || 
            roadName.trim().isEmpty() || brgyCode.trim().isEmpty() || brgyName.trim().isEmpty() || landmark.trim().isEmpty())         
            return false;

        if (at == assetType.Roadway) 
            return st != null && lanes != null && lanes > 0 && spanm == null && bridgemt == null;
        
        else if (at == assetType.Bridge) 
            return spanm != null && spanm.compareTo(BigDecimal.ZERO) > 0 && bridgemt != null && st == null && lanes == null;
        
        return false;
    }

    public void setRoadNo(String roadNo) 
    {
        this.roadNo = roadNo;
    }

    public void setRoadName(String roadName) 
    {
        this.roadName = roadName;
    }

    public void setBrgyCode(String brgyCode) 
    {
        this.brgyCode = brgyCode;
    }

    public void setBrgyName(String brgyName) 
    {
        this.brgyName = brgyName;
    }

    public void setLandmark(String landmark) 
    {
        this.landmark = landmark;
    }

    public void setAssetType(assetType at) 
    {
        this.at = at;
    }

    public void setSurface(surfaceType st) 
    {
        this.st = st;
    }

    public void setLanes(Integer lanes) 
    {
        this.lanes = lanes;
    }

    public void setSpanm(BigDecimal spanm) 
    {
        this.spanm = spanm;
    }

    public void setBridgemt(bridgeMaterial bridgemt) 
    {
        this.bridgemt = bridgemt;
    }

    public void setRevNo(int revNo) 
    {
        this.revNo = revNo;
    }

    public String getRoadNo() 
    {
        return roadNo;
    }

    public String getRoadName() 
    {
        return roadName;
    }

    public String getBrgyCode() 
    {
        return brgyCode;
    }

    public String getBrgyName() 
    {
        return brgyName;
    }

    public String getLandmark() 
    {
        return landmark;
    }

    public assetType getAssetType() 
    {
        return at;
    }

    public surfaceType getSurface() 
    {
        return st;
    }

    public Integer getLanes() 
    {
        return lanes;
    }

    public BigDecimal getSpanm() 
    {
        return spanm;
    }

    public bridgeMaterial getBridgemt() 
    {
        return bridgemt;
    }

    public int getRevNo() 
    {
        return revNo;
    }

    public boolean isExactPhysicalType(Road r)
    {
        return r != null && this.at == r.at;
    }

    @Override
    public String toString() 
    {
        return "Road [roadNo=" + roadNo + ", roadName=" + roadName 
        + ", assetType=" + at + ", brgyName=" + brgyName + "]";
    }
}