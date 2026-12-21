import { Download, RefreshCw } from "lucide-react";
import { useCallback, useEffect, useState } from "react";
import { fullDay } from "../format";
import { loadVersions, RELEASES_URL, type Version, type Versions } from "../versions";
import { StateBlock } from "./StateBlock";
import { Button, buttonVariants } from "./ui/button";

type State = { loading: boolean; error: string; versions: Versions | null };

function Row(props: { title: string; who: string; data: Version | null }) {
  return (
    <div className="flex flex-col items-start gap-2.5 border-rule border-b px-[18px] py-4 last:border-b-0">
      <div className="flex min-w-0 flex-col gap-0.5">
        <b className="font-medium">{props.title}</b>
        <span className="text-[13px] text-faint">{props.who}</span>
        {props.data ? (
          <>
            <span
              dir="ltr"
              className="mt-1 mb-0.5 self-start font-medium text-[20px] leading-[1.2]"
            >
              {props.data.version}
            </span>
            <span className="text-[13px] text-faint">نُشرت {fullDay(props.data.at)}</span>
          </>
        ) : (
          <span className="text-[13px] text-red">تعذّر الجلب</span>
        )}
      </div>
      {props.data ? (
        <a
          href={props.data.url}
          className={buttonVariants({ variant: "outline", size: "sm", className: "h-[30px]" })}
        >
          <Download aria-hidden strokeWidth={1.75} />
          تنزيل APK
        </a>
      ) : null}
    </div>
  );
}

/** The latest customer release and team build, read from GitHub; the refresh button skips the cache. */
export function VersionsPanel() {
  const [state, setState] = useState<State>({ loading: true, error: "", versions: null });
  const load = useCallback((force: boolean) => {
    setState((current) => ({ ...current, loading: true, error: "" }));
    loadVersions(force).then(
      (versions) => setState({ loading: false, error: "", versions }),
      (error: unknown) => setState({ loading: false, error: String(error), versions: null }),
    );
  }, []);
  useEffect(() => load(false), [load]);
  const releases = (
    <a className="text-ink underline decoration-[#62666d] underline-offset-3" href={RELEASES_URL}>
      كل الإصدارات على GitHub
    </a>
  );
  return (
    <section
      aria-labelledby="versions-h"
      className="min-w-0 rounded-[var(--r-panel)] border bg-[#ffffff03]"
    >
      <div className="flex min-h-[52px] items-center gap-2.5 border-b px-[18px] py-3.5">
        <h2 id="versions-h" className="m-0 font-bold text-base">
          آخر نسخة من التطبيق
        </h2>
        <Button
          variant="ghost"
          size="icon-sm"
          aria-label="تحديث"
          className="ms-auto text-[var(--muted)]"
          disabled={state.loading}
          onClick={() => load(true)}
        >
          <RefreshCw aria-hidden strokeWidth={1.75} />
        </Button>
      </div>
      <StateBlock
        loading={state.loading}
        error={state.error}
        empty={false}
        emptyTitle=""
        emptyText=""
        rows={2}
        onRetry={() => load(true)}
        failedNote={releases}
      >
        <Row
          title="نسخة الزبائن"
          who="الإصدار الرسمي الذي يثبّته أصحاب المتاجر"
          data={state.versions?.client ?? null}
        />
        <Row
          title="نسخة المطورين"
          who="بناء الفريق من فرع dev للتجربة"
          data={state.versions?.team ?? null}
        />
        <div className="px-[18px] py-3 text-[13px] text-[var(--muted)]">{releases}</div>
      </StateBlock>
    </section>
  );
}
