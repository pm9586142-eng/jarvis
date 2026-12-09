/**
 * Applies HUD accent theme and custom hex color variables to document.documentElement instantly without reload.
 */
export function applyAccentColorToDocument(accentTheme, customHex) {
  if (typeof document === 'undefined') return;
  const theme = accentTheme || 'cyan';
  document.documentElement.setAttribute('data-accent', theme);

  if (theme === 'custom') {
    const rawHex = customHex || '#00F0FF';
    const cleanHex = rawHex.startsWith('#') ? rawHex : `#${rawHex}`;
    const r = parseInt(cleanHex.slice(1, 3), 16) || 0;
    const g = parseInt(cleanHex.slice(3, 5), 16) || 0;
    const b = parseInt(cleanHex.slice(5, 7), 16) || 0;

    document.documentElement.style.setProperty('--cyan-primary', cleanHex);
    document.documentElement.style.setProperty('--am-cyan', cleanHex);
    document.documentElement.style.setProperty('--cyan-ice', cleanHex);
    document.documentElement.style.setProperty('--accent-rgb', `${r}, ${g}, ${b}`);
  } else {
    document.documentElement.style.removeProperty('--cyan-primary');
    document.documentElement.style.removeProperty('--am-cyan');
    document.documentElement.style.removeProperty('--cyan-ice');
    document.documentElement.style.removeProperty('--accent-rgb');
  }
}
