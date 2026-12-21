import { CalendarPlus, ChevronDown } from "lucide-react";
import type { Store } from "../api";
import { DAY_MS, fullDay } from "../format";
import { arabicDays } from "../subscription";
import { Button } from "./ui/button";
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuGroup,
  DropdownMenuItem,
  DropdownMenuLabel,
  DropdownMenuTrigger,
} from "./ui/dropdown-menu";

const LONGER = [90, 180, 365];

/** Split button: one tap for the usual 30 days, the chevron for longer periods with their end date. */
export function ExtendButton(props: { store: Store; onExtend: (days: number) => void }) {
  // Extending adds to the current end, or to today when the subscription already ended.
  const from = Math.max(Date.now(), props.store.subscriptionExpiresAt ?? 0);
  return (
    <span className="inline-flex">
      <Button
        variant="outline"
        size="sm"
        className="h-[30px] rounded-e-none"
        onClick={() => props.onExtend(30)}
      >
        <CalendarPlus aria-hidden strokeWidth={1.75} />
        تمديد 30 يومًا
      </Button>
      <DropdownMenu>
        <DropdownMenuTrigger
          render={
            <Button
              variant="outline"
              size="icon-sm"
              aria-label="مدة أخرى"
              className="-ms-px size-[30px] rounded-s-none"
            />
          }
        >
          <ChevronDown aria-hidden strokeWidth={1.75} />
        </DropdownMenuTrigger>
        <DropdownMenuContent align="end" sideOffset={6} dir="rtl" className="min-w-[230px]">
          <DropdownMenuGroup>
            <DropdownMenuLabel>تمديد {props.store.name}</DropdownMenuLabel>
            {LONGER.map((days) => (
              <DropdownMenuItem
                key={days}
                className="h-[34px]"
                onClick={() => props.onExtend(days)}
              >
                {arabicDays(days)}
                <span className="ms-auto text-faint text-xs">
                  حتى {fullDay(from + days * DAY_MS)}
                </span>
              </DropdownMenuItem>
            ))}
          </DropdownMenuGroup>
        </DropdownMenuContent>
      </DropdownMenu>
    </span>
  );
}
