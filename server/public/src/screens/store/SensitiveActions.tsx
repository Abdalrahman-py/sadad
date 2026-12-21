import { Button } from "@/components/ui/button";
import type { Store } from "../../api";
import type { StoreActions } from "../../model";
import { useActions } from "../../react/controller-context";
import { Panel } from "./ActivityFeed";

interface Row {
  title: string;
  why: string;
  run: (actions: StoreActions) => void;
}

/**
 * The account actions, each through the controller's danger dialog. An archived account offers
 * only unarchiving: the api refuses every other action while it is archived.
 */
function rows(store: Store): Row[] {
  const unarchive: Row = {
    title: "إلغاء الأرشفة",
    why: "يعود الحساب مجمّدًا مع دفتره؛ فعّله واعتمد جهازًا جديدًا بعد ذلك.",
    run: (actions) => actions.storeAction("unarchive"),
  };
  if (store.archived) return [unarchive];
  return [
    store.status === "active"
      ? {
          title: "تجميد المتجر",
          why: "يتوقف التطبيق على كل أجهزة المتجر حتى تفعّله.",
          run: (actions) => actions.setStatus("suspended"),
        }
      : {
          title: "تفعيل المتجر",
          why: "يعود التطبيق للعمل على أجهزة المتجر.",
          run: (actions) => actions.setStatus("active"),
        },
    {
      title: "إنهاء كل الجلسات",
      why: "تخرج كل الأجهزة ويدخل صاحب المتجر من جديد.",
      run: (actions) => actions.storeAction("end-sessions"),
    },
    {
      title: "إلغاء كل الأجهزة",
      why: "تُلغى كل الأجهزة المعتمدة، ويحتاج كل هاتف اعتمادًا جديدًا.",
      run: (actions) => actions.storeAction("revoke-all"),
    },
    {
      title: "أرشفة المتجر",
      why: "يختفي من القوائم ويبقى سجله ودفتره كما هما.",
      run: (actions) => actions.storeAction("archive"),
    },
  ];
}

export function SensitiveActions(props: { store: Store }) {
  const actions = useActions();
  return (
    <Panel id="danger-h" title="إجراءات حساسة" danger>
      {rows(props.store).map((row) => (
        <div
          key={row.title}
          className="flex items-center gap-4 border-rule border-b px-[18px] py-3.5 last:border-b-0"
        >
          <div className="flex min-w-0 flex-col gap-0.5">
            <b className="font-medium">{row.title}</b>
            <span className="text-[12.5px] text-faint">{row.why}</span>
          </div>
          <Button
            variant="outline"
            size="sm"
            className="ms-auto h-[30px] shrink-0"
            onClick={() => row.run(actions)}
          >
            {row.title}
          </Button>
        </div>
      ))}
    </Panel>
  );
}
