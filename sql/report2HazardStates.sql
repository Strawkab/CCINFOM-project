SELECT	r.roadno, r.roadname, r.assetype,
		COUNT(h.hazardno) AS hazardCtr,
        MIN(h.reportdt) AS initialDate,
        MAX(h.reportdt) AS recentDate
FROM	road AS r	LEFT JOIN hazard AS h
					ON	r.roadno = h.roadno
					AND	h.reportdt
                    BETWEEN	? AND ?