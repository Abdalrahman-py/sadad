import { createContext, type ReactNode, use, useSyncExternalStore } from "react";
import type { Controller } from "../controller";

const ControllerContext = createContext<Controller | null>(null);

export function ControllerProvider(props: { controller: Controller; children: ReactNode }) {
  return <ControllerContext value={props.controller}>{props.children}</ControllerContext>;
}

/** The controller: every action the screens call. */
export function useActions(): Controller {
  const controller = use(ControllerContext);
  if (!controller) throw new Error("useActions() needs a <ControllerProvider>");
  return controller;
}

/** The current model; the component re-renders whenever the controller publishes a new one. */
export function useModel() {
  const controller = useActions();
  return useSyncExternalStore(controller.subscribe, controller.getSnapshot);
}
