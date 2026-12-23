-- 旧版 TXT/MD 解析只写 content，parse_status 默认是 PENDING；补正后才能导入真题和导出。
UPDATE study_course.material_page p
JOIN study_course.material m ON m.id = p.material_id
SET p.parse_status = 'SUCCESS',
    p.doc_type = 'TEXT'
WHERE p.parse_status <> 'SUCCESS'
  AND p.content IS NOT NULL
  AND TRIM(p.content) <> ''
  AND (LOWER(COALESCE(m.file_name, '')) LIKE '%.txt' OR LOWER(COALESCE(m.file_name, '')) LIKE '%.md');
