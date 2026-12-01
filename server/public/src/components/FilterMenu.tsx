import { ChevronDown, ListFilter } from "lucide-react";
import { fmt } from "../format";
import { type DotTone, StatusDot } from "./StatusMark";
import { Button } from "./ui/button";
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuRadioGroup,
  DropdownMenuRadioItem,
  DropdownMenuTrigger,
} from "./ui/dropdown-menu";

export interface FilterOption<T extends string> {
  id: T;
  label: string;
  dot: DotTone;
  count: number;
}

/** One button naming the current filter and its count; its menu picks another. */
export function FilterMenu<T extends string>(props: {
  label: string;
  value: T;
  options: FilterOption<T>[];
  onChange: (value: T) => void;
}) {
  const current = props.options.find((option) => option.id === props.value);
  return (
    <DropdownMenu>
      <DropdownMenuTrigger render={<Button variant="outline" className="h-8 gap-1.5" />}>
        <ListFilter aria-hidden strokeWidth={1.75} />
        {props.label}: {current?.label}
        <span className="text-faint">{fmt(current?.count)}</span>
        <ChevronDown aria-hidden strokeWidth={1.75} />
      </DropdownMenuTrigger>
      <DropdownMenuContent align="start" sideOffset={6} dir="rtl" className="min-w-[210px]">
        <DropdownMenuRadioGroup
          value={props.value}
          onValueChange={(value) => props.onChange(value as T)}
        >
          {props.options.map((option) => (
            <DropdownMenuRadioItem key={option.id} value={option.id} className="h-[34px] gap-2.5">
              <StatusDot tone={option.dot} />
              {option.label}
              <span className="ms-auto text-faint text-xs">{fmt(option.count)}</span>
            </DropdownMenuRadioItem>
          ))}
        </DropdownMenuRadioGroup>
      </DropdownMenuContent>
    </DropdownMenu>
  );
}
