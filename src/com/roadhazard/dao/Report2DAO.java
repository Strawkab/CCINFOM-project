package com.roadhazard.dao;

import java.util.ArrayList;
import java.util.List;
import java.time.LocalDate;
import java.sql.*;

import com.roadhazard.model.Report2Show;

public class Report2DAO
{
    private String dbURL = "jdbc:mysql://localhost:3306/G07_roadhaz?useSSL=false&serverTimezone=UTC";
    private String dbUsername = "root";
    private String dbPassword = "";

    private Connection getConnection() throws SQLException
    {
        return DriverManager.getConnection(dbURL, dbUsername, dbPassword);
    }

    public List<Report2Show> makeReport2(LocalDate firstDate, LocalDate lastDate, int minHazardCtr, String optionalAssetType, String optionalRoadNumber)
    {
        List<Report2Show> documentRecords = new ArrayList<>();
        StringBuilder sql = new StringBuilder
        (
            "SELECT	r.roadno, r.roadname, r.assetype, " +
            "COUNT(h.hazardno) AS hazardCtr, " +
            "MIN(h.reportdt) AS initialDate, " +
            "MAX(h.reportdt) AS recentDate " +
            "FROM	road AS r " +
            "LEFT JOIN      hazard AS h ON r.roadno = h.roadno " +
            "AND	h.reportdt BETWEEN	? AND ? "
        );

        boolean roadNumberFiltered = (optionalRoadNumber != null && !optionalRoadNumber.trim().isEmpty());
        boolean assetTypeFiltered = (optionalAssetType != null && !optionalAssetType.trim().isEmpty());

        if (roadNumberFiltered)
            sql.append("AND r.roadno = ? ");

        if (assetTypeFiltered)
            sql.append("AND r.assetype = ? ");

        sql.append("GROUP BY r.roadno, r.roadname, r.assetype ");
        sql.append("HAVING COUNT(h.hazardno) >= ? ");
        sql.append("ORDER BY hazardCtr DESC, r.roadno DESC;");

        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement(sql.toString()))
        {
            int index = 1;
            ps.setDate(index++, Date.valueOf(firstDate));
            ps.setDate(index++, Date.valueOf(lastDate));

            if (roadNumberFiltered)
                ps.setString(index++, optionalRoadNumber.trim());

            if (assetTypeFiltered)
                ps.setString(index++, optionalAssetType.trim());

            ps.setInt(index, minHazardCtr);

            try (ResultSet rs = ps.executeQuery())
            {
                while (rs.next())
                {
                    String roadNo = rs.getString("roadno");
                    String roadName = rs.getString("roadname");
                    String assetType = rs.getString("assetype");
                    int hazardCtr = rs.getInt("hazardCtr");

                    Date first = rs.getDate("initialDate");
                    LocalDate firstDisplayedDate = null;

                    if (first != null)
                        firstDisplayedDate = first.toLocalDate();

                    Date last = rs.getDate("recentDate");
                    LocalDate lastDisplayedDate = null;

                    if (last != null)
                        lastDisplayedDate = last.toLocalDate();

                    Report2Show r2s = new Report2Show(roadNo, roadName, assetType, hazardCtr, firstDisplayedDate, lastDisplayedDate);

                    documentRecords.add(r2s);
                }
            }
        }

        catch (SQLException se)
        {
            se.printStackTrace();
        }

        return documentRecords;
    }
}