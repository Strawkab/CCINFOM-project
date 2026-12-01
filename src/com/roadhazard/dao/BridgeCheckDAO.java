package com.roadhazard.dao;

import java.sql.*;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import com.roadhazard.model.BridgeCheck;

public class BridgeCheckDAO
{
    private String dbURL = "jdbc:mysql://localhost:3306/G07_roadhaz?useSSL=false&serverTimezone=UTC";
    private String dbUser = "root";
    private String dbPassword = "";

    public Connection getConnection() throws SQLException
    {
        return DriverManager.getConnection(dbURL, dbUser, dbPassword);
    }

    public boolean addBridgeCheck(BridgeCheck bc) 
    {
        if (!bc.validateBridgeCheckRules()) 
        {
            System.err.println("Invalid! Bridge check rules not followed.");
            return false;
        }

        if (!isAssetBridge(bc.getRoadNo())) 
        {
            System.err.println("Invalid! Target asset is not identified as a Bridge.");
            return false;
        }

        String sql = "INSERT INTO bridgecheck (checkno, roadno, checkdt, checkby, jointcon, bearcon, notes, revno) " +
                     "VALUES (?, ?, ?, ?, ?, ?, ?, 1)";

        try (Connection c = getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) 
        {
            ps.setString(1, bc.getCheckNo());
            ps.setString(2, bc.getRoadNo());
            ps.setDate(3, Date.valueOf(bc.getCheckDt()));
            ps.setString(4, bc.getCheckBy());
            ps.setString(5, bc.getJointCon().name());
            ps.setString(6, bc.getBearCon().name());
            ps.setString(7, bc.getNotes());

            return ps.executeUpdate() > 0;
        } 
        
        catch (SQLException se) 
        {
            se.printStackTrace();
            return false;
        }
    }

    public boolean isAssetBridge(String roadNo) 
    {
        String sql = "SELECT assetype FROM road WHERE roadno = ?";

        try (Connection c = getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) 
        {
            ps.setString(1, roadNo);

            try (ResultSet rs = ps.executeQuery()) 
            {
                if (rs.next()) 
                {
                    String assetType = rs.getString("assetype");
                    return "Bridge".equalsIgnoreCase(assetType);
                }
            }
        } 
        
        catch (SQLException se) 
        {
            se.printStackTrace();
        }
        
        return false;
    }

    public List<BridgeCheck> searchBridgeChecks(String checkNo, String roadNo, LocalDate startDate, LocalDate endDate, String checkBy, String condition)
    {
        List<BridgeCheck> check = new ArrayList<>();
        StringBuilder sql = new StringBuilder("SELECT * FROM bridgecheck WHERE 1=1");
        List<Object> param = new ArrayList<>();

        if (checkNo != null && !checkNo.trim().isEmpty())
        {
            sql.append(" AND UPPER(checkno) LIKE ?");
            param.add("%" + checkNo.trim().toUpperCase() + "%");
        }

        if (roadNo != null && !roadNo.trim().isEmpty())
        {
            sql.append(" AND UPPER(roadno) LIKE ?");
            param.add("%" + roadNo.trim().toUpperCase() + "%");
        }

        if (startDate != null)
        {
            sql.append(" AND checkdt >= ?");
            param.add(Date.valueOf(startDate));
        }

        if (endDate != null)
        {
            sql.append(" AND checkdt <= ?");
            param.add(Date.valueOf(endDate));
        }

        if (checkBy != null && !checkBy.trim().isEmpty())
        {
            sql.append(" AND LOWER(checkby) LIKE ?");
            param.add("%" + checkBy.trim().toLowerCase() + "%");
        }

        if (condition != null && !condition.trim().isEmpty() && !condition.trim().equalsIgnoreCase("ALL"))
        {
            sql.append(" AND (jointcon = ? OR bearcon = ?)");
            param.add(condition.trim());
            param.add(condition.trim());
        }

        sql.append(" ORDER BY checkdt DESC, checkno DESC");

        try (Connection c = getConnection();
             PreparedStatement ps = c.prepareStatement(sql.toString()))
        {
            for (int i = 0; i < param.size(); i++)
                ps.setObject(i + 1, param.get(i));

            try (ResultSet rs = ps.executeQuery())
            {
                while (rs.next())
                {
                    check.add(mapResultSetToBridgeCheck(rs));
                }
            }
        }

        catch (SQLException se)
        {
            se.printStackTrace();
        }

        return check;
    }

    public BridgeCheck getBridgeCheckByNo(String checkNo) 
    {
        String sql = "SELECT * FROM bridgecheck WHERE checkno = ?";

        try (Connection c = getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) 
        {
            ps.setString(1, checkNo);

            try (ResultSet rs = ps.executeQuery()) 
            {
                if (rs.next()) 
                    return mapResultSetToBridgeCheck(rs);
            }
        } 
        
        catch (SQLException se) 
        {
            se.printStackTrace();
        }

        return null;
    }

    public boolean updateBridgeCheck(BridgeCheck bc) 
    {
        if (!bc.validateBridgeCheckRules()) 
        {
            System.err.println("Invalid! It was unable to be updated.");
            return false;
        }

        String sql = "UPDATE bridgecheck SET checkdt = ?, checkby = ?, jointcon = ?, bearcon = ?, notes = ?, revno = revno + 1 " +
                     "WHERE checkno = ? AND revno = ?";

        try (Connection c = getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) 
        {
            ps.setDate(1, Date.valueOf(bc.getCheckDt()));
            ps.setString(2, bc.getCheckBy());
            ps.setString(3, bc.getJointCon().name());
            ps.setString(4, bc.getBearCon().name());
            ps.setString(5, bc.getNotes());
            ps.setString(6, bc.getCheckNo());
            ps.setInt(7, bc.getRevNo()); 

            return ps.executeUpdate() > 0;
        } 
        
        catch (SQLException se) 
        {
            se.printStackTrace();
            return false;
        }
    }

    public boolean removeBridgeCheck(String checkNo) 
    {
        String sql = "DELETE FROM bridgecheck WHERE checkno = ?";

        try (Connection c = getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) 
        {
            ps.setString(1, checkNo);
            return ps.executeUpdate() > 0;
        } 
        
        catch (SQLException se) 
        {
            se.printStackTrace();
            return false;
        }
    }

    public BridgeCheck mapResultSetToBridgeCheck(ResultSet rs) throws SQLException 
    {
        BridgeCheck bc = new BridgeCheck();

        bc.setCheckNo(rs.getString("checkno"));
        bc.setRoadNo(rs.getString("roadno"));
        
        Date checkDt = rs.getDate("checkdt");

        if (checkDt != null) 
            bc.setCheckDt(checkDt.toLocalDate());
        
        bc.setCheckBy(rs.getString("checkby"));
        bc.setJointCon(BridgeCheck.ConditionStatus.valueOf(rs.getString("jointcon")));
        bc.setBearCon(BridgeCheck.ConditionStatus.valueOf(rs.getString("bearcon")));
        bc.setNotes(rs.getString("notes"));
        bc.setRevNo(rs.getInt("revno"));

        return bc;
    }
}