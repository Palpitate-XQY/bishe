<script setup lang="ts">
import { HERO_BACKGROUND_IMAGE_URL } from '@/constants/background'
</script>

<template>
  <div class="min-h-screen relative overflow-x-hidden">
    <div class="fixed inset-0 z-0 pointer-events-none overflow-hidden">
      <img
        :src="HERO_BACKGROUND_IMAGE_URL"
        alt=""
        title="Global Smart Community Background"
        class="h-full w-full object-cover"
        loading="eager"
        aria-hidden="true"
      >
    </div>
    <div class="relative z-10">
      <router-view />
    </div>
  </div>
</template>
