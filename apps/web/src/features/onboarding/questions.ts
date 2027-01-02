import type { OnboardingUpdate } from './api';

export type AnswerKey = Exclude<keyof OnboardingUpdate, 'skip'>;
export type Answers = Partial<Record<AnswerKey, string>>;

export interface Question {
  key: AnswerKey;
  title: string;
  help: string;
  options: Array<{ value: string; label: string }>;
}

export const questions: Question[] = [
  {
    key: 'role',
    title: 'What do you do?',
    help: 'This helps us choose sensible examples.',
    options: [
      { value: 'engineer', label: 'Engineer' },
      { value: 'engineering_lead', label: 'Engineering lead' },
      { value: 'founder', label: 'Founder' },
      { value: 'student', label: 'Student' },
      { value: 'other', label: 'Something else' },
    ],
  },
  {
    key: 'teamSize',
    title: 'How big is your team?',
    help: 'Count the people who work on your code.',
    options: [
      { value: '1', label: 'Just me' },
      { value: '2-10', label: '2 to 10' },
      { value: '11-50', label: '11 to 50' },
      { value: '51+', label: 'More than 50' },
    ],
  },
  {
    key: 'mainProblem',
    title: 'What do you need most help with?',
    help: 'Pick the closest one.',
    options: [
      { value: 'bug fixes', label: 'Fixing bugs' },
      { value: 'tests', label: 'Writing tests' },
      { value: 'new features', label: 'Building features' },
      { value: 'safe delegation', label: 'Trusting AI changes' },
      { value: 'documentation', label: 'Keeping docs up to date' },
    ],
  },
];

/** No answers at all counts as skipping, so the record stays truthful. */
export function toUpdate(answers: Answers): OnboardingUpdate {
  const hasAnswer = questions.some(({ key }) => answers[key]);
  if (!hasAnswer) return { skip: true };
  return {
    role: answers.role ?? null,
    teamSize: answers.teamSize ?? null,
    mainProblem: answers.mainProblem ?? null,
  };
}
