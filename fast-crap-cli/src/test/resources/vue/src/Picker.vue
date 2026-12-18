<script setup lang="ts" generic="T extends Record<string, unknown> & { id: number }">
import { computed } from 'vue';

const props = defineProps<{ items: T[] }>();
const emit = defineEmits<{ pick: [item: T] }>();

const total = computed(() => props.items.length);

function label(item: T): string {
  return item.id > 0 ? `item ${item.id}` : 'none';
}

function pick(item: T): void {
  if (item.id > 0) {
    emit('pick', item);
  }
}
</script>

<template>
  <ul v-if="total > 0">
    <li v-for="item in items" :key="item.id" @click="pick(item)">{{ label(item) }}</li>
  </ul>
  <p v-else>empty</p>
</template>
