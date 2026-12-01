package com.roadhazard.dao;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.math.BigDecimal;
import com.roadhazard.model.Road;

public class RoadDAO
{
    private String dbURL = "jdbc:mysql://localhost:3306/G07_roadhaz?useSSL=false&serverTimezone=UTC";
    private String dbUser = "root";
    private String dbPassword = "";

    public Connection getConnection() throws SQLException
    {
        return DriverManager.getConnection(dbURL, dbUser, dbPassword);
    }

    public boolean addRoad(Road r)
    {
        if (!r.validateAssetRules())
        {
            System.err.println("Invalid! Road object is unable to follow domain rules.");
            return false;
        }

        String sql = "INSERT INTO road (roadno, roadname, brgycode, brgyname, landmark, assetype, surface, lanes, spanm, bridgemt, revno) " +
                     "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 1)";
        
        try (Connection c = getConnection();
            PreparedStatement ps = c.prepareStatement(sql))
        {
            ps.setString(1, r.getRoadNo());
            ps.setString(2, r.getRoadName());
            ps.setString(3, r.getBrgyCode());
            ps.setString(4, r.getBrgyName());
            ps.setString(5, r.getLandmark());
            ps.setString(6, r.getAssetType().name());

            if (r.getAssetType() == Road.assetType.Roadway)
            {
                ps.setString(7, r.getSurface().name());
                ps.setInt(8, r.getLanes());
                ps.setNull(9, Types.DECIMAL);
                ps.setNull(10, Types.VARCHAR);
            }

            else
            {
                ps.setNull(7, Types.VARCHAR);
                ps.setNull(8, Types.SMALLINT);
                ps.setBigDecimal(9, r.getSpanm());
                ps.setString(10, r.getBridgemt().name());
            }

            int involvedRows = ps.executeUpdate();
            return involvedRows > 0;
        }
        
        catch (SQLException se)
        {
            se.printStackTrace();
            return false;
        }
    }

    public Road getRoadByNo(String roadNo) 
    {
        String sql = "SELECT * FROM road WHERE roadno = ?";

        try (Connection c = getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) 
        {
            ps.setString(1, roadNo);

            try (ResultSet rs = ps.executeQuery()) 
            {
                if (rs.next()) 
                    return mapResultSetToRoad(rs);
            }
        } 
        
        catch (SQLException se) 
        {
            se.printStackTrace();
        }

        return null;
    }

    public List<Road> searchRoads(String roadNo, String roadName, String brgy, String landmark, String assetType)
    {
        List<Road> r = new ArrayList<>();
        StringBuilder sql = new StringBuilder("SELECT * FROM road WHERE 1=1");
        List<Object> param = new ArrayList<>();

        if (roadNo != null && !roadNo.trim().isEmpty())
        {
            sql.append(" AND UPPER(roadno) LIKE ?");
            param.add("%" + roadNo.trim().toUpperCase() + "%");
        }

        if (roadName != null && !roadName.trim().isEmpty())
        {
            sql.append(" AND LOWER(roadname) LIKE ?");
            param.add("%" + roadName.trim().toLowerCase() + "%");
        }

        if (brgy != null && !brgy.trim().isEmpty())
        {
            sql.append(" AND (UPPER(brgycode) LIKE ? OR LOWER(brgyname) LIKE ?)");
            String trimmed = brgy.trim();
            param.add("%" + trimmed.toUpperCase() + "%");
            param.add("%" + trimmed.toLowerCase() + "%");
        }

        if (landmark != null && !landmark.trim().isEmpty())
        {
            sql.append(" AND LOWER(landmark) LIKE ?");
            param.add("%" + landmark.trim().toLowerCase() + "%");
        }

        if (assetType != null && !assetType.trim().isEmpty() && !assetType.trim().equalsIgnoreCase("ALL"))
        {
            sql.append(" AND assetype = ?");
            param.add(assetType.trim());
        }

        sql.append(" ORDER BY roadname ASC, roadno ASC");

        try (Connection c = getConnection();
             PreparedStatement ps = c.prepareStatement(sql.toString()))
        {
            for (int i = 0; i < param.size(); i++)
                ps.setObject(i + 1, param.get(i));

            try (ResultSet rs = ps.executeQuery())
            {
                while (rs.next())
                {
                    r.add(mapResultSetToRoad(rs));
                }
            }
        }
        catch (SQLException se)
        {
            se.printStackTrace();
        }

        return r;
    }

    public boolean updateRoad(Road r) 
    {
        if (!r.validateAssetRules()) 
        {
            System.err.println("Invalid! It is unable to be validated.");
            return false;
        }

        Road er = getRoadByNo(r.getRoadNo());
        if (er != null && er.getAssetType() != r.getAssetType()) 
        {
            if (hasDependents(r.getRoadNo())) 
            {
                System.err.println("Invalid! It is blocked.");
                return false;
            }
        }

        String sql = "UPDATE road SET roadname = ?, brgycode = ?, brgyname = ?, landmark = ?, " +
                     "assetype = ?, surface = ?, lanes = ?, spanm = ?, bridgemt = ?, revno = revno + 1 " +
                     "WHERE roadno = ? AND revno = ?";

        try (Connection c = getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) 
        {
            ps.setString(1, r.getRoadName());
            ps.setString(2, r.getBrgyCode());
            ps.setString(3, r.getBrgyName());
            ps.setString(4, r.getLandmark());
            ps.setString(5, r.getAssetType().name());

            if (r.getAssetType() == Road.assetType.Roadway) 
            {
                ps.setString(6, r.getSurface().name());
                ps.setInt(7, r.getLanes());
                ps.setNull(8, Types.DECIMAL);
                ps.setNull(9, Types.VARCHAR);
            } 
            
            else 
            {
                ps.setNull(6, Types.VARCHAR);
                ps.setNull(7, Types.SMALLINT);
                ps.setBigDecimal(8, r.getSpanm());
                ps.setString(9, r.getBridgemt().name());
            }

            ps.setString(10, r.getRoadNo());
            ps.setInt(11, r.getRevNo());

            int involvedRows = ps.executeUpdate();
            
            if (involvedRows > 0) 
            {
                synchronizeBarangayName(c, r.getBrgyCode(), r.getBrgyName());
                return true;
            }

        } 
        
        catch (SQLException se) 
        {
            se.printStackTrace();
        }

        return false;
    }

    public void synchronizeBarangayName(Connection c, String brgyCode, String brgyName) throws SQLException 
    {
        String sql = "UPDATE road SET brgyname = ? WHERE brgycode = ?";
        
        try (PreparedStatement ps = c.prepareStatement(sql)) 
        {
            ps.setString(1, brgyName);
            ps.setString(2, brgyCode);
            ps.executeUpdate();
        }
    }

    public boolean hasDependents(String roadNo) 
    {
        String checkHazard = "SELECT COUNT(*) FROM hazard WHERE roadno = ?";
        String checkBridge = "SELECT COUNT(*) FROM bridgecheck WHERE roadno = ?";

        try (Connection c = getConnection()) 
        {
            try (PreparedStatement ps = c.prepareStatement(checkHazard)) 
            {
                ps.setString(1, roadNo);

                try (ResultSet rs = ps.executeQuery()) 
                {
                    if (rs.next() && rs.getInt(1) > 0) 
                        return true;
                }
            }

            try (PreparedStatement ps = c.prepareStatement(checkBridge)) 
            {
                ps.setString(1, roadNo);

                try (ResultSet rs = ps.executeQuery()) 
                {
                    if (rs.next() && rs.getInt(1) > 0) 
                        return true;
                }
            }
        } 
        
        catch (SQLException se) 
        {
            se.printStackTrace();
        }

        return false;
    }

    public boolean removeRoad(String roadNo) 
    {
        if (hasDependents(roadNo)) 
        {
            System.err.println("Invalid! It was unable to be removed.");
            return false;
        }

        String sql = "DELETE FROM road WHERE roadno = ?";

        try (Connection c = getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) 
        {
            ps.setString(1, roadNo);
            return ps.executeUpdate() > 0;
        } 
        
        catch (SQLException se) 
        {
            se.printStackTrace();
            return false;
        }
    }

    public Road mapResultSetToRoad(ResultSet rs) throws SQLException 
    {
        Road r = new Road();
        r.setRoadNo(rs.getString("roadno"));
        r.setRoadName(rs.getString("roadname"));
        r.setBrgyCode(rs.getString("brgycode"));
        r.setBrgyName(rs.getString("brgyname"));
        r.setLandmark(rs.getString("landmark"));
        r.setAssetType(Road.assetType.valueOf(rs.getString("assetype")));
        
        String surface = rs.getString("surface");

        if (surface != null) 
            r.setSurface(Road.surfaceType.valueOf(surface));
        
        int lanes = rs.getInt("lanes");

        if (!rs.wasNull()) 
            r.setLanes(lanes);
        
        BigDecimal spanm = rs.getBigDecimal("spanm");

        if (spanm != null) 
            r.setSpanm(spanm);
        
        String bridgemt = rs.getString("bridgemt");

        if (bridgemt != null) 
            r.setBridgemt(Road.bridgeMaterial.valueOf(bridgemt));
        
        r.setRevNo(rs.getInt("revno"));
        return r;
    }
}