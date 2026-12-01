package com.roadhazard.dao;

import java.sql.*;
import java.time.LocalDate;
import com.roadhazard.model.WorkOrder;

public class WorkOrderDAO
{
    private String dbURL = "jdbc:mysql://localhost:3306/G07_roadhaz?useSSL=false&serverTimezone=UTC";
    private String dbUser = "root";
    private String dbPassword = "";

    public Connection getConnection() throws SQLException
    {
        return DriverManager.getConnection(dbURL, dbUser, dbPassword);
    }

    public boolean addWorkOrder(WorkOrder wo) 
    {
        if (!wo.validateBasicRules() || wo.getIssueDt().isAfter(LocalDate.now())) 
        {
            System.err.println("Invalid! WorkOrder basic rules or issue date rules were not followed.");
            return false;
        }

        if (hasActiveWorkOrderForHazard(wo.getHazardNo())) 
        {
            System.err.println("Invalid! Hazard now has an active work order ('Assigned' or 'InProgress').");
            return false;
        }

        if (!isContractorActive(wo.getContNo())) 
        {
            System.err.println("Invalid! Assigned contractor is not active.");
            return false;
        }

        String hazardSql = "SELECT status, inspdate FROM hazard WHERE hazardno = ?";
        String contractorSql = "SELECT active, regdate FROM contractor WHERE contno = ?";
        String activeOrderSql = "SELECT COUNT(*) FROM workorder WHERE hazardno = ? AND STATUS IN ('Assigned', 'InProgress')";
        String addSql = "INSERT INTO workorder (workno, hazardno, contno, issuedt, targetdt, scope, status, revno) " +
                        "VALUES (?, ?, ?, ?, ?, ?, 'Assigned', 1)";

        try (Connection c = getConnection())
        {
            c.setAutoCommit(false);

            try (PreparedStatement hs = c.prepareStatement(hazardSql);
                PreparedStatement cs = c.prepareStatement(contractorSql);
                PreparedStatement aos = c.prepareStatement(activeOrderSql);
                PreparedStatement as = c.prepareStatement(addSql))
            {
                hs.setString(1, wo.getHazardNo());

                try (ResultSet hrs = hs.executeQuery())
                {
                    if (!hrs.next())
                    {
                        c.rollback();
                        System.err.println("Invalid! Specific hazard not found.");
                        return false;
                    }

                    String hStatus = hrs.getString("status");
                    Date inspDate = hrs.getDate("inspdate");

                    if (!"Confirmed".equals(hStatus) || inspDate == null || wo.getIssueDt().isBefore(inspDate.toLocalDate()))
                    {
                        c.rollback();
                        System.err.println("Invalid! Hazard should be Confirmed and assessment date should come before issue date.");
                        return false;
                    }
                }

                cs.setString(1, wo.getContNo());

                try (ResultSet rs = cs.executeQuery())
                {
                    if (!rs.next() || rs.getInt("active") != 1)
                    {
                        c.rollback();
                        System.err.println("Invalid! Contractor is either inactive or missing.");
                        return false;
                    }

                    Date regDate = rs.getDate("regdate");

                    if (regDate != null && wo.getIssueDt().isBefore(regDate.toLocalDate()))
                    {
                        c.rollback();
                        System.err.println("Invalid! Contractor registration date should come before issue date.");
                        return false;
                    }
                }
                
                aos.setString(1, wo.getHazardNo());

                try (ResultSet ars = aos.executeQuery())
                {
                    if (ars.next() && ars.getInt(1) > 0)
                    {
                        c.rollback();
                        System.err.println("Invalid! Hazard currently has an active work order.");
                        return false;
                    }
                }

                as.setString(1, wo.getWorkNo());
                as.setString(2, wo.getHazardNo());
                as.setString(3, wo.getContNo());
                as.setDate(4, Date.valueOf(wo.getIssueDt()));
                as.setDate(5, Date.valueOf(wo.getTargetDt()));
                as.setString(6, wo.getScope());

                boolean added = as.executeUpdate() > 0;

                if (added)
                    c.commit();

                else
                    c.rollback();

                return added;
            }

            catch (SQLException se) 
            {
                c.rollback();
                throw se;
            }

            finally
            {
                c.setAutoCommit(true);
            }
        } 
        
        catch (SQLException se) 
        {
            se.printStackTrace();
            return false;
        }
    }

    public boolean hasActiveWorkOrderForHazard(String hazardNo) 
    {
        String sql = "SELECT COUNT(*) FROM workorder WHERE hazardno = ? AND status IN ('Assigned', 'InProgress')";

        try (Connection c = getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) 
        {
            ps.setString(1, hazardNo);

            try (ResultSet rs = ps.executeQuery()) 
            {
                if (rs.next()) 
                    return rs.getInt(1) > 0;
            }
        } 
        
        catch (SQLException se) 
        {
            se.printStackTrace();
        }

        return false;
    }

    public boolean isContractorActive(String contNo) 
    {
        String sql = "SELECT active FROM contractor WHERE contno = ?";

        try (Connection c = getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) 
        {
            ps.setString(1, contNo);

            try (ResultSet rs = ps.executeQuery()) 
            {
                if (rs.next()) 
                    return rs.getInt("active") == 1;
            }
        } 
        
        catch (SQLException se) 
        {
            se.printStackTrace();
        }

        return false;
    }

    public WorkOrder getWorkOrderByNo(String workNo) 
    {
        String sql = "SELECT * FROM workorder WHERE workno = ?";
        
        try (Connection c = getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) 
        {
            ps.setString(1, workNo);

            try (ResultSet rs = ps.executeQuery()) 
            {
                if (rs.next()) 
                    return mapResultSetToWorkOrder(rs);
            }
        } 
        
        catch (SQLException se) 
        {
            se.printStackTrace();
        }

        return null;
    }

    public boolean updateWorkOrder(WorkOrder wo) 
    {
        if (wo == null || !wo.validateBasicRules())
        {
            System.err.println("Invalid! WorkOrder basic rules were not followed.");
            return false;
        }

        if (wo.getStatus() == WorkOrder.workStatus.Completed && !wo.validateCompletion(null))
        {
            System.err.println("Invalid! Completed WorkOrder needs verifier, finish date, and valid completion date.");
            return false;
        }

        if (wo.getStatus() == WorkOrder.workStatus.Cancelled && !wo.validateCancellation())
        {
            System.err.println("Invalid! Cancelled WorkOrder needs remarks.");
            return false;
        }
        
        String sql = "UPDATE workorder SET scope = ?, targetdt = ?, status = ?, finishdt = ?, verifyby = ?, remarks = ?, revno = revno + 1 " +
                     "WHERE workno = ? AND revno = ?";

        try (Connection c = getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) 
        {
            ps.setString(1, wo.getScope());
            ps.setDate(2, Date.valueOf(wo.getTargetDt()));
            ps.setString(3, wo.getStatus().name());
            
            if (wo.getFinishDt() != null) 
                ps.setDate(4, Date.valueOf(wo.getFinishDt()));
            
            else 
                ps.setNull(4, Types.DATE);
            
            ps.setString(5, wo.getVerifyBy());
            ps.setString(6, wo.getRemarks());
            ps.setString(7, wo.getWorkNo());
            ps.setInt(8, wo.getRevNo()); 

            return ps.executeUpdate() > 0;
        } 
        
        catch (SQLException se) 
        {
            se.printStackTrace();
            return false;
        }
    }

    private boolean hasWorkLogs(String workNo) 
    {
        String sql = "SELECT COUNT(*) FROM worklog WHERE workno = ?";

        try (Connection c = getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) 
        {
            ps.setString(1, workNo);

            try (ResultSet rs = ps.executeQuery()) 
            {
                if (rs.next()) 
                    return rs.getInt(1) > 0;
            }
        } 
        
        catch (SQLException se) 
        {
            se.printStackTrace();
            return false;
        }
        
        return false;
    }

    public boolean removeWorkOrder(String workNo) 
    {
        WorkOrder alive = getWorkOrderByNo(workNo);

        if (alive == null)
            return false;

        if (alive.getStatus() == WorkOrder.workStatus.Completed || alive.getStatus() == WorkOrder.workStatus.Cancelled)
        {
            System.err.println("Invalid! Completed or cancelled WorkOrders were unable to be removed.");
            return false;
        }

        if (hasWorkLogs(workNo)) 
        {
            System.err.println("Invalid! It was unable to be removed.");
            return false;
        }

        String sql = "DELETE FROM workorder WHERE workno = ?";

        try (Connection c = getConnection();
            PreparedStatement ps = c.prepareStatement(sql)) 
        {
            ps.setString(1, workNo);
            return ps.executeUpdate() > 0;
        } 
        
        catch (SQLException se) 
        {
            se.printStackTrace();
            return false;
        }
    }

    public WorkOrder mapResultSetToWorkOrder(ResultSet rs) throws SQLException 
    {
        WorkOrder wo = new WorkOrder();

        wo.setWorkNo(rs.getString("workno"));
        wo.setHazardNo(rs.getString("hazardno"));
        wo.setContNo(rs.getString("contno"));
        
        Date issueDt = rs.getDate("issuedt");

        if (issueDt != null) 
            wo.setIssueDt(issueDt.toLocalDate());
        
        Date targetDt = rs.getDate("targetdt");

        if (targetDt != null) 
            wo.setTargetDt(targetDt.toLocalDate());
        
        wo.setScope(rs.getString("scope"));
        wo.setStatus(WorkOrder.workStatus.valueOf(rs.getString("status")));
        
        Date finishDt = rs.getDate("finishdt");

        if (finishDt != null) 
            wo.setFinishDt(finishDt.toLocalDate());
        
        wo.setVerifyBy(rs.getString("verifyby"));
        wo.setRemarks(rs.getString("remarks"));
        wo.setRevNo(rs.getInt("revno"));

        return wo;
    }
}