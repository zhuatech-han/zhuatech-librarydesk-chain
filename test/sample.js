export const sample = (n = 0) => {
  const p = String(978700019810 + n);
  const isbn =
    p +
    ((10 -
      ([...p].reduce((v, a, i) => v + Number(a) * (i % 2 ? 3 : 1), 0) % 10)) %
      10);
  return {
    isbn,
    title:
      [
        "苔藓观察手册",
        "沿河的邮局",
        "建筑的尺度",
        "木星来信",
        "山谷里的植物课",
        "夜航日记",
        "藏在街角的博物馆",
        "森林里的钟表匠",
        "与候鸟同行",
        "活字印刷小史",
        "一粒种子的四季",
        "海岸线自然笔记",
        "月亮与潮汐",
        "风从南方来",
      ][n] || "图书 " + n,
    author: ["林青", "唐雨", "周禾", "陆原"][n % 4],
    publisher: "青石出版社",
    category: ["自然", "文学", "人文", "绘本"][n % 4],
    price: (23 + n * 1.5).toFixed(2),
    branch: n % 3 === 1 ? "社区馆" : "中心馆",
    shelf: "A-" + (20 + n),
    qty: "1",
  };
};
export function batch(n = 12) {
  return Array.from({ length: n }, (_, i) =>
    Object.values(sample(i)).join("\t"),
  ).join("\n");
}
