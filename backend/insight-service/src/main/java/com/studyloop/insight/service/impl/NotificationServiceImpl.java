package com.studyloop.insight.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.studyloop.insight.entity.Mastery;
import com.studyloop.insight.entity.Notification;
import com.studyloop.insight.mapper.MasteryMapper;
import com.studyloop.insight.mapper.NotificationMapper;
import com.studyloop.insight.service.NotificationService;
import com.studyloop.insight.vo.NotificationVO;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class NotificationServiceImpl implements NotificationService {

    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(NotificationServiceImpl.class);

    private final NotificationMapper notificationMapper;
    private final MasteryMapper masteryMapper;

    public NotificationServiceImpl(NotificationMapper notificationMapper, MasteryMapper masteryMapper) {
        this.notificationMapper = notificationMapper;
        this.masteryMapper = masteryMapper;
    }

    @Override
    public Map<String, Object> list(Long userId, int page, int size) {
        refreshDue(userId);

        int current = Math.max(1, page);
        int pageSize = Math.max(1, Math.min(size, 50));
        int offset = (current - 1) * pageSize;

        long total = notificationMapper.selectCount(new QueryWrapper<Notification>().eq("user_id", userId));
        long unread = notificationMapper.selectCount(new QueryWrapper<Notification>()
                .eq("user_id", userId)
                .isNull("read_at"));

        QueryWrapper<Notification> wrapper = new QueryWrapper<>();
        wrapper.eq("user_id", userId);
        wrapper.orderByDesc("created_at");
        wrapper.last("limit " + offset + "," + pageSize);
        List<Notification> rows = notificationMapper.selectList(wrapper);
        List<NotificationVO> items = new java.util.ArrayList<>();
        for (Notification row : rows) {
            NotificationVO vo = new NotificationVO();
            vo.setId(row.getId());
            vo.setType(row.getType());
            vo.setTitle(row.getTitle());
            vo.setContent(row.getContent());
            vo.setReadAt(row.getReadAt());
            vo.setCreatedAt(row.getCreatedAt());
            items.add(vo);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("unread", unread);
        result.put("total", total);
        result.put("page", current);
        result.put("size", pageSize);
        result.put("hasMore", offset + items.size() < total);
        result.put("items", items);
        return result;
    }

    @Override
    public void markAllRead(Long userId) {
        UpdateWrapper<Notification> wrapper = new UpdateWrapper<>();
        wrapper.eq("user_id", userId);
        wrapper.isNull("read_at");
        wrapper.set("read_at", LocalDateTime.now());
        notificationMapper.update(null, wrapper);
    }

    @Override
    public List<Notification> latest(Long userId, int limit) {
        QueryWrapper<Notification> wrapper = new QueryWrapper<>();
        wrapper.eq("user_id", userId);
        wrapper.orderByDesc("created_at");
        wrapper.last("limit " + Math.max(1, Math.min(limit, 50)));
        return notificationMapper.selectList(wrapper);
    }

    /** 今天有到期的知识点就写一条，同一天不会重复 */
    private void refreshDue(Long userId) {
        LocalDate today = LocalDate.now();

        QueryWrapper<Mastery> dueWrapper = new QueryWrapper<>();
        dueWrapper.eq("user_id", userId);
        dueWrapper.le("next_review", today);
        long due = masteryMapper.selectCount(dueWrapper);
        if (due == 0) {
            return;
        }

        String dedupKey = "DUE:" + today;
        QueryWrapper<Notification> existsWrapper = new QueryWrapper<>();
        existsWrapper.eq("user_id", userId);
        existsWrapper.eq("dedup_key", dedupKey);
        if (notificationMapper.selectCount(existsWrapper) > 0) {
            return;
        }

        Notification notification = new Notification();
        notification.setUserId(userId);
        notification.setType("DUE");
        notification.setTitle("今日待练");
        notification.setContent("有 " + due + " 个知识点到期，记得复习");
        notification.setDedupKey(dedupKey);
        notification.setCreatedAt(LocalDateTime.now());
        try {
            notificationMapper.insert(notification);
        } catch (org.springframework.dao.DuplicateKeyException e) {
            // 并发下另一个请求已经写入了同一天的提醒
            LOG.debug("今日待练提醒已存在：{}", dedupKey);
        }
    }
}
