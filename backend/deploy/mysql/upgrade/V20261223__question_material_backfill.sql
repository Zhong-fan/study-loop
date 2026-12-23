USE study_review;

-- 自动出题曾把主题/知识串题目的证据 material_id 落成默认值 1；
-- 以题目主知识点的归属资料为准修复来源，仅改当前来源无效的题目，可重复执行。
UPDATE question q
JOIN study_course.knowledge k
  ON k.id = q.knowledge_id
 AND k.user_id = q.user_id
 AND k.course_id = q.course_id
 AND k.deleted = 0
JOIN study_course.material m
  ON m.id = k.material_id
 AND m.user_id = q.user_id
 AND m.course_id = q.course_id
 AND m.deleted = 0
LEFT JOIN study_course.material current_material
  ON current_material.id = q.material_id
 AND current_material.user_id = q.user_id
 AND current_material.course_id = q.course_id
 AND current_material.deleted = 0
SET q.material_id = k.material_id,
    q.updated_at = NOW()
WHERE q.deleted = 0
  AND current_material.id IS NULL
  AND (q.material_id IS NULL OR q.material_id <> k.material_id);
