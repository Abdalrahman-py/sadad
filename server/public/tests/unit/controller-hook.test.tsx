import { act, cleanup, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it } from "vitest";
import type { Api } from "../../src/api";
import { Controller } from "../../src/controller";
import { ControllerProvider, useActions, useModel } from "../../src/react/controller-context";
import type { SessionPort } from "../../src/session";
import { loadedModel } from "./support";

const session: SessionPort = {
  current: async () => null,
  signIn: async () => {
    throw new Error("not used");
  },
  signOut: async () => undefined,
};

afterEach(cleanup);

function Filter() {
  const model = useModel();
  return <p>{model.stores.filter}</p>;
}

describe("controller hooks", () => {
  it("re-renders a useModel() component when the controller changes the model", () => {
    const controller = new Controller(session, {} as Api);
    controller.model = loadedModel("admin");
    render(
      <ControllerProvider controller={controller}>
        <Filter />
      </ControllerProvider>,
    );
    expect(screen.getByText("all")).toBeTruthy();

    act(() => controller.setStoreFilter("suspended"));

    expect(screen.getByText("suspended")).toBeTruthy();
  });

  it("useActions() returns the controller", () => {
    const controller = new Controller(session, {} as Api);
    let actions: unknown;
    function Probe() {
      actions = useActions();
      return null;
    }
    render(
      <ControllerProvider controller={controller}>
        <Probe />
      </ControllerProvider>,
    );
    expect(actions).toBe(controller);
  });
});
