// Small pieces the views share. lit-html escapes every interpolated value; no view builds HTML
// from strings.
import { html, nothing, type TemplateResult } from "lit-html";
import { fmt } from "../format";
import type { PageStep } from "../model";

export const pager = (
  label: string,
  page: { cursors: (string | undefined)[]; next: string | null; loading: boolean },
  step: (step: PageStep) => void,
): TemplateResult => html`
  <nav class="pager" aria-label=${label}>
    <button type="button" class="btn btn-soft btn-sm" ?disabled=${page.cursors.length <= 1 || page.loading}
      @click=${() => step("prev")}>السابق</button>
    <span class="small muted" role="status">صفحة ${fmt(page.cursors.length)}</span>
    <button type="button" class="btn btn-soft btn-sm" ?disabled=${!page.next || page.loading}
      @click=${() => step("next")}>التالي</button>
  </nav>
`;

export const loadState = (state: { loading: boolean; error: string }) =>
  state.error
    ? html`<p class="form-error" role="alert">${state.error}</p>`
    : state.loading
      ? html`<p class="loading" role="status">جارٍ التحميل…</p>`
      : nothing;

const searchTimers = new Map<string, ReturnType<typeof setTimeout>>();

/** A search box that asks once the typing pauses. */
export function searchBox(label: string, value: string, search: (q: string) => void) {
  return html`<label class="search">
    <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.5"
      stroke-linecap="round" aria-hidden="true"><circle cx="11" cy="11" r="7"/><path d="M20 20l-3.5-3.5"/></svg>
    <input type="search" aria-label=${label} placeholder=${label} .value=${value} maxlength="120"
      @input=${(event: InputEvent) => {
        const q = (event.currentTarget as HTMLInputElement).value.trim();
        clearTimeout(searchTimers.get(label));
        searchTimers.set(
          label,
          setTimeout(() => search(q), 300),
        );
      }}>
  </label>`;
}

export const PERMISSIONS = {
  contacts: "جهات الاتصال",
  debts: "الديون",
  payments: "الدفعات",
  reports: "الكشوفات والتقارير",
  analytics: "الإحصائيات",
  export: "التصدير",
  whatsapp: "WhatsApp",
  appLock: "قفل التطبيق",
} as const;

export type Permission = keyof typeof PERMISSIONS;

/** Every permission, true when its box is ticked. */
export function readPermissions(form: FormData): Record<Permission, boolean> {
  const ticked = new Set(form.getAll("perm"));
  return Object.fromEntries(
    Object.keys(PERMISSIONS).map((name) => [name, ticked.has(name)]),
  ) as Record<Permission, boolean>;
}
