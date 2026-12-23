import { defineStore } from 'pinia';
import { ref, watch } from 'vue';

const SIDEBAR_KEY = 'cmmr.layout.sidebar-collapsed';

export const useLayoutStore = defineStore('layout', () => {
    const sidebarCollapsed = ref(localStorage.getItem(SIDEBAR_KEY) === '1');
    const mobileDrawerOpen = ref(false);

    const persistSidebar = () => {
        localStorage.setItem(SIDEBAR_KEY, sidebarCollapsed.value ? '1' : '0');
    };

    const setSidebarCollapsed = (value: boolean) => {
        sidebarCollapsed.value = value;
        persistSidebar();
    };

    const toggleSidebar = () => setSidebarCollapsed(!sidebarCollapsed.value);

    const openMobileDrawer = () => {
        mobileDrawerOpen.value = true;
        document.body.style.overflow = 'hidden';
    };

    const closeMobileDrawer = () => {
        mobileDrawerOpen.value = false;
        document.body.style.overflow = '';
    };

    watch(sidebarCollapsed, persistSidebar);

    return {
        sidebarCollapsed,
        mobileDrawerOpen,
        toggleSidebar,
        setSidebarCollapsed,
        openMobileDrawer,
        closeMobileDrawer
    };
});
