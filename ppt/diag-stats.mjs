import mysql from "mysql2/promise";

const conn = await mysql.createConnection({
  host: "localhost",
  user: "root",
  password: "123456",
  database: "StudyHelper",
});

await conn.query("SET sql_mode = (SELECT @@sql_mode)");

const sid = "007ab69de1af44338fb84af58edc7c4e";

const queries = {
  countByStudent: `SELECT COUNT(*) FROM learning_record WHERE student_id = ?`,
  selectRecentByStudent: `SELECT * FROM learning_record WHERE student_id = ? ORDER BY created_at DESC LIMIT 30`,
  selectDistinctDates: `SELECT DISTINCT DATE(created_at) AS date FROM learning_record WHERE student_id = ? ORDER BY date DESC`,
  statsByType: `SELECT task_type AS taskType, COUNT(*) AS count, COALESCE(AVG(score),0) AS avgScore, COALESCE(SUM(duration),0) AS totalDuration FROM learning_record WHERE student_id = ? GROUP BY task_type ORDER BY count DESC`,
  statsByWeek: `SELECT CONCAT(YEAR(created_at), '-W', LPAD(WEEK(created_at, 1), 2, '0')) AS week, COUNT(*) AS taskCount, COALESCE(AVG(score),0) AS avgScore FROM learning_record WHERE student_id = ? AND created_at >= DATE_SUB(NOW(), INTERVAL 8 WEEK) GROUP BY week ORDER BY week ASC`,
  statsByDay: `SELECT DATE(created_at) AS date, COUNT(*) AS taskCount, COALESCE(SUM(duration),0) AS totalDuration FROM learning_record WHERE student_id = ? AND created_at >= DATE_SUB(NOW(), INTERVAL 7 DAY) GROUP BY DATE(created_at) ORDER BY date ASC`,
};

for (const [name, sql] of Object.entries(queries)) {
  try {
    const [rows] = await conn.query(sql, [sid]);
    console.log(`OK   ${name} -> ${JSON.stringify(rows).slice(0, 300)}`);
  } catch (e) {
    console.log(`FAIL ${name} -> ${e.code}: ${e.message}`);
  }
}

// also dump table columns
try {
  const [cols] = await conn.query(`SHOW COLUMNS FROM learning_record`);
  console.log("COLUMNS:", cols.map(c => c.Field).join(", "));
} catch (e) {
  console.log("SHOW COLUMNS FAIL:", e.message);
}

await conn.end();