package com.roadhazard.model;

import java.util.Collections;
import java.util.List;
import java.time.LocalDate;

import com.roadhazard.model.Report2Show;
import com.roadhazard.dao.Report2DAO;

public class Report2Filter
{
    private Report2DAO r2d;

    public Report2Filter()
    {
        this.r2d = new Report2DAO();
    }

    public List<Report2Show> getRefinedReport2(LocalDate firstDate, LocalDate lastDate, int minHazardCtr, String optionalAssetType, String optionalRoadNumber)
    {
        if (firstDate == null || lastDate == null || firstDate.isAfter(lastDate))
        {
            System.err.println("Invalid! The first date should be on or before last date.");
            return Collections.emptyList();
        }

        if (minHazardCtr < 0)
        {
            System.err.println("Invalid! The minimum hazard count should be at least zero.");
            return Collections.emptyList();
        }

        String cleanedAssetType = null;

        if (optionalAssetType != null)
        {
            String cutAssetType = optionalAssetType.trim();

            if (!cutAssetType.isEmpty() && !cutAssetType.equalsIgnoreCase("ALL"))
                cleanedAssetType = cutAssetType;
        }

        String cleanedRoadNumber = null;

        if (optionalRoadNumber != null)
        {
            String cutRoadNumber = optionalRoadNumber.trim();

            if (!cutRoadNumber.isEmpty())
                cleanedRoadNumber = cutRoadNumber.toUpperCase();
        }

        return r2d.makeReport2(firstDate, lastDate, minHazardCtr, cleanedAssetType, cleanedRoadNumber);
    }
}