package com.studyloop.common.context;

import com.studyloop.common.exception.BizException;
import com.studyloop.common.result.ErrorCode;

/**
 * 保存"当前请求是谁发的"。
 * <p>
 * 网关校验完 token 后，会把用户 id 放进请求头 X-User-Id；
 * UserInterceptor 把请求头读出来存进这里，业务代码就不必每个方法都传 userId。
 * <p>
 * 用完必须清理（拦截器的 afterCompletion 里做），否则线程池复用时会串数据。
 */
public class UserContext {

    private static final ThreadLocal<Long> USER_ID = new ThreadLocal<>();
    private static final ThreadLocal<String> ROLE = new ThreadLocal<>();
    /** 管理员内容模式下的目标用户；普通请求为空 */
    private static final ThreadLocal<Long> CONTENT_OWNER_ID = new ThreadLocal<>();

    private UserContext() {
    }

    public static void set(Long userId) {
        USER_ID.set(userId);
    }

    public static void set(Long userId, String role) {
        USER_ID.set(userId);
        ROLE.set(role);
        CONTENT_OWNER_ID.remove();
    }

    public static void set(Long userId, String role, Long contentOwnerId) {
        USER_ID.set(userId);
        ROLE.set(role);
        CONTENT_OWNER_ID.set(contentOwnerId);
    }

    public static Long get() {
        return USER_ID.get();
    }

    /** 业务代码取当前用户；没取到说明没登录，直接抛 401 */
    public static Long requireUserId() {
        Long userId = USER_ID.get();
        if (userId == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED);
        }
        return userId;
    }

    public static String getRole() {
        return ROLE.get();
    }

    /**
     * 内容数据归属者：普通请求就是当前用户；管理员内容模式下是目标用户。
     * 只用于课程/资料/知识点/题目等“内容”数据，不用于作答/交卷。
     */
    public static Long getContentOwnerId() {
        Long owner = CONTENT_OWNER_ID.get();
        return owner != null ? owner : USER_ID.get();
    }

    public static Long requireContentOwnerId() {
        Long owner = getContentOwnerId();
        if (owner == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED);
        }
        return owner;
    }

    public static boolean isContentMode() {
        Long owner = CONTENT_OWNER_ID.get();
        Long user = USER_ID.get();
        return owner != null && !owner.equals(user);
    }

    public static boolean isAdmin() {
        return "ADMIN".equalsIgnoreCase(ROLE.get());
    }

    /** 管理员写接口用；学生访问返回 2002 */
    public static void requireAdmin() {
        requireUserId();
        String role = ROLE.get();
        if (role == null || !"ADMIN".equalsIgnoreCase(role)) {
            throw new BizException(ErrorCode.FORBIDDEN, "只有管理员可以执行这个操作");
        }
    }

    public static void clear() {
        USER_ID.remove();
        ROLE.remove();
        CONTENT_OWNER_ID.remove();
    }
}
