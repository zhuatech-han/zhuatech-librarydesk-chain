<!-- 知华科技（上海如静知华信息科技有限公司） · https://www.zhuatech.cn/ · 商业授权微信 zhuatech / zhuatech2 -->
<script setup>
defineProps({ text: { type: String, required: true } });
</script>
<template>
  <span
    class="record-status"
    :class="{
      'record-status--success': [
        '成功',
        '启用',
        '正常',
        '在架',
        '可借',
        '已还',
        '相符',
        '已到馆',
      ].includes(text),
      pending: ['待自提', '待发出', '待验收', '待续审', '等待到馆'].includes(
        text,
      ),
      current: ['运送中', '在借', '借出', '已锁定'].includes(text),
      'record-status--error': ['失败', '拒绝', '报损', '有差异'].includes(text),
    }"
    ><i class="record-status-dot" aria-hidden="true"></i>{{ text || "—" }}</span
  >
</template>
