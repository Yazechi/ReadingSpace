export function useCoverTilt(maxDeg = 5.5) {
  function onMouseMove(e: MouseEvent) {
    const el = e.currentTarget as HTMLElement | null;
    if (!el) return;
    const rect = el.getBoundingClientRect();
    if (!rect.width || !rect.height) return;
    const px = (e.clientX - rect.left) / rect.width;
    const py = (e.clientY - rect.top) / rect.height;
    const rotY = (px - 0.5) * maxDeg * 2;
    const rotX = (0.5 - py) * maxDeg * 2;
    el.style.transform = `perspective(820px) rotateX(${rotX.toFixed(2)}deg) rotateY(${rotY.toFixed(2)}deg) translateY(-3px) scale(1.015)`;
    el.style.setProperty("--glare-x", `${(px * 100).toFixed(1)}%`);
    el.style.setProperty("--glare-y", `${(py * 100).toFixed(1)}%`);
  }

  function onMouseLeave(e: MouseEvent) {
    const el = e.currentTarget as HTMLElement | null;
    if (!el) return;
    el.style.transform = "";
  }

  return { onMouseMove, onMouseLeave };
}

export function useMagnetic(strength = 4) {
  function onMouseMove(e: MouseEvent) {
    const el = e.currentTarget as HTMLElement | null;
    if (!el) return;
    const rect = el.getBoundingClientRect();
    if (!rect.width || !rect.height) return;
    const dx = ((e.clientX - rect.left) / rect.width - 0.5) * 2 * strength;
    const dy = ((e.clientY - rect.top) / rect.height - 0.5) * 2 * strength;
    el.style.transform = `translate3d(${dx.toFixed(1)}px, ${dy.toFixed(1)}px, 0)`;
  }

  function onMouseLeave(e: MouseEvent) {
    const el = e.currentTarget as HTMLElement | null;
    if (!el) return;
    el.style.transform = "";
  }

  return { onMouseMove, onMouseLeave };
}
