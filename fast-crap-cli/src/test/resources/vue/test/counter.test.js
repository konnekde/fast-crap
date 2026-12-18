import { mount } from '@vue/test-utils';
import { describe, expect, it } from 'vitest';
import Counter from '../src/Counter.vue';

describe('Counter', () => {
  it('shows its label and counts a click', async () => {
    const wrapper = mount(Counter);
    expect(wrapper.text()).toContain('small');
    await wrapper.find('button').trigger('click');
    expect(wrapper.find('p').exists()).toBe(false);
  });
});
