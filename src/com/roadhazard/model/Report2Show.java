package com.roadhazard.model;

import java.time.LocalDate;

public class Report2Show
{
    private String roadNumber;
    private String roadName;
    private String assetType;
    private int hazardCtr;
    private LocalDate firstDate;
    private LocalDate lastDate;

    public Report2Show(String roadNumber, String roadName, String assetType, int hazardCtr, LocalDate firstDate, LocalDate lastDate)
    {
        this.roadNumber = roadNumber;
        this.roadName = roadName;
        this.assetType = assetType;
        this.hazardCtr = hazardCtr;
        this.firstDate = firstDate;
        this.lastDate = lastDate;
    }

    public void setRoadNumber(String roadNumber)
    {
        this.roadNumber = roadNumber;
    }

    public void setRoadName(String roadName)
    {
        this.roadName = roadName;
    }

    public void setAssetType(String assetType)
    {
        this.assetType = assetType;
    }

    public void setHazardCtr(int hazardCtr)
    {
        this.hazardCtr = hazardCtr;
    }

    public void setFirstDate(LocalDate firstDate)
    {
        this.firstDate = firstDate;
    }

    public void setLastDate(LocalDate lastDate)
    {
        this.lastDate = lastDate;
    }

    public String getRoadNumber()
    {
        return roadNumber;
    }

    public String getRoadName()
    {
        return roadName;
    }

    public String getAssetType()
    {
        return assetType;
    }

    public int getHazardCtr()
    {
        return hazardCtr;
    }

    public LocalDate getFirstDate()
    {
        return firstDate;
    }

    public LocalDate getLastDate()
    {
        return lastDate;
    }

    @Override
    public String toString()
    {
        return "report2Show [roadNumber=" + roadNumber 
               + ", roadName=" + roadName 
               + ", assetType=" + assetType 
               + ", hazardCtr=" + hazardCtr 
               + ", firstDate=" + firstDate 
               + ", lastDate=" + lastDate + "]";
    }
}