import { mount } from '@vue/test-utils';
import { describe, expect, it } from 'vitest';
import Picker from '../src/Picker.vue';

describe('Picker', () => {
  it('lists its items', () => {
    const wrapper = mount(Picker, { props: { items: [{ id: 1 }, { id: 0 }] } });
    expect(wrapper.text()).toContain('item 1');
    expect(wrapper.text()).toContain('none');
  });
});
