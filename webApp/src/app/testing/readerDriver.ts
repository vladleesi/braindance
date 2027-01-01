// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { AnswerOf, Choices, ReaderAnswer, ReaderRequest, Unnumbered } from "../importFile/messages";
import { createReader } from "../importFile/reader";

/** The day every reader test and shared case takes for today. */
export const CASES_TODAY = new Date(2026, 11, 30);

/** The reader without its worker: one request in, the answers it posted out. */
export function readerDriver(today: () => Date = () => CASES_TODAY) {
    const posted: ReaderAnswer[] = [];
    const read = createReader((answer) => posted.push(answer), today);
    let n = 0;

    async function send(request: Unnumbered<ReaderRequest>): Promise<ReaderAnswer> {
        n += 1;
        await read({ ...request, n } as ReaderRequest);
        const answer = posted.at(-1);
        if (!answer || answer.n !== n) throw new Error(`no answer to ${request.type}`);
        return answer;
    }

    return {
        posted,
        send,
        openFile: (content: string | Uint8Array<ArrayBuffer>, name = "games.csv") =>
            send({ type: "openFile", file: new File([content], name) }),
        openList: (text: string, splitCommas: boolean | null = null) => send({ type: "openList", text, splitCommas }),
    };
}

/** [answer] as the kind a test expects, or a failure that shows what came instead. */
export function expectAnswer<Type extends ReaderAnswer["type"]>(answer: ReaderAnswer, type: Type): AnswerOf<Type> {
    if (answer.type !== type) throw new Error(`expected ${type}, got ${JSON.stringify(answer).slice(0, 400)}`);
    return answer as AnswerOf<Type>;
}

/** The guesses with every open question given a plain answer, so a test can ask for rows. */
export function answered(choices: Choices, more: Partial<Choices> = {}): Choices {
    return {
        ...choices,
        statusOfAll: "backlog",
        played: "completed",
        words: choices.words.map(([word, status]) => [word, status ?? "backlog"]),
        otherWords: "backlog",
        bestScore: choices.bestScore ?? 5,
        dateOrder: choices.dateOrder ?? "day",
        unit: choices.unit ?? "hours",
        longNotes: "shorten",
        ...more,
    };
}
