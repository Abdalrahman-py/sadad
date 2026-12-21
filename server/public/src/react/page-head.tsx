import { createContext, type ReactNode, use, useEffect, useState } from "react";

/** What a screen puts in the sheet header: its h1 and its primary action. */
export interface PageHead {
  title: string;
  action?: ReactNode;
}

const EMPTY: PageHead = { title: "" };

// Two contexts: screens only set, so a header update does not re-render the screen that caused it.
const SetHeadContext = createContext<((head: PageHead) => void) | null>(null);
const HeadContext = createContext<PageHead>(EMPTY);

export function PageHeadProvider(props: { children: ReactNode }) {
  const [head, setHead] = useState(EMPTY);
  return (
    <SetHeadContext value={setHead}>
      <HeadContext value={head}>{props.children}</HeadContext>
    </SetHeadContext>
  );
}

/** A screen calls this with its title (empty for breadcrumbs) and optional primary action. */
export function usePageHead(title: string, action?: ReactNode) {
  const setHead = use(SetHeadContext);
  useEffect(() => {
    setHead?.({ title, action });
    return () => setHead?.(EMPTY);
  }, [setHead, title, action]);
}

/** The header the current screen asked for; read by SheetHeader. */
export const usePageHeadValue = (): PageHead => use(HeadContext);
