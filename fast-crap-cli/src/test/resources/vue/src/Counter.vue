<template>
  <div>
    <button @click="increment">{{ label }}</button>
    <p v-if="count > 3">many</p>
  </div>
</template>

<script>
export default {
  name: 'Counter',
  methods: {
    shout(text) {
      if (text) {
        return text.toUpperCase();
      }
      return '';
    },
  },
};
</script>

<script setup>
import { computed, ref } from 'vue';

const count = ref(0);

function increment() {
  if (count.value > 10) {
    count.value = 0;
  } else {
    count.value++;
  }
}

const label = computed(() => (count.value > 5 ? 'big' : 'small'));
</script>

<style scoped>
p { color: red; }
</style>
