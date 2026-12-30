<template><WritePage :key="$route.fullPath" /></template>
<script setup lang="ts">
import WritePage from '~/pages/write.vue'
definePageMeta({middleware:'admin',layout:'admin'})
</script>
