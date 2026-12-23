export function clearSession() {
    for (const key of ['token', 'user', 'contentOwnerId', 'contentOwnerName']) {
        localStorage.removeItem(key);
    }
}

// 仅提前排除损坏或过期的 JWT，签名和账号状态仍由网关校验。
export function hasSession(): boolean {
    const token = localStorage.getItem('token');
    if (!token) return false;
    const parts = token.split('.');
    if (parts.length === 3 && parts.every(Boolean)) {
        try {
            const raw = parts[1].replace(/-/g, '+').replace(/_/g, '/');
            const payload = raw + '='.repeat((4 - (raw.length % 4)) % 4);
            const { exp } = JSON.parse(atob(payload));
            if (Number.isFinite(exp) && exp * 1000 > Date.now()) return true;
        } catch {
            // 损坏的本地缓存与已过期会话统一清理。
        }
    }
    clearSession();
    return false;
}
