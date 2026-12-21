import { usePageHead } from "../react/page-head";

/** A screen whose ticket (191-196) has not ported it yet. An empty title shows breadcrumbs. */
export function Placeholder(props: { title: string }) {
  usePageHead(props.title);
  return <p className="text-[var(--muted)]">قيد النقل</p>;
}
