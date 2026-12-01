SELECT		r.roadno, r.roadname, r.assetype,
			COUNT(h.hazardno) AS hazardCtr,
			MIN(h.reportdt) AS initialDate,
			MAX(h.reportdt) AS recentDate
FROM		road AS r	LEFT JOIN hazard AS h
						ON	r.roadno = h.roadno
						AND	h.reportdt
						BETWEEN	? AND ?
WHERE		(? IS NULL OR ? = '' OR r.roadno = ?)
AND			(? IS NULL OR ? = '' OR UPPER(?) = 'ALL' OR r.assetype = ?)
GROUP BY	r.roadno, r.roadname, r.assetype
HAVING		COUNT(h.hazardno) >= ?
ORDER BY	hazardCtr DESC, r.roadno DESC;