import { createBrowserRouter, type RouteObject } from 'react-router-dom';
import { AppLayout } from '../layouts/AppLayout';
import { PublicLayout } from '../layouts/PublicLayout';
import { RequireAuth, RequireOnboarding } from './guards';
import { RoutePlaceholder } from './RoutePlaceholder';

export const appRoutes: RouteObject[] = [
  {
    element: <PublicLayout />,
    children: [
      {
        path: '/',
        element: (
          <RoutePlaceholder
            title="SynForge AI"
            routePattern="/"
            description="Your AI engineering team does the work — the evidence shows what is proven, and you decide what ships."
            suggestedLink={{ to: '/sample-passport', label: 'View Sample Passport' }}
          />
        ),
      },
      {
        path: '/how-it-works',
        element: (
          <RoutePlaceholder
            title="How It Works"
            routePattern="/how-it-works"
            description="Overview of Work Contracts, live activity timelines, Trust Passports, and human-gated merges."
          />
        ),
      },
      {
        path: '/employees',
        element: (
          <RoutePlaceholder
            title="Example AI Employees"
            routePattern="/employees"
            description="Catalogue preview of the six AI employee roles."
          />
        ),
      },
      {
        path: '/pricing',
        element: (
          <RoutePlaceholder
            title="Pricing"
            routePattern="/pricing"
            description="Pricing details are TBD and payments are not enabled in MVP."
          />
        ),
      },
      {
        path: '/security',
        element: (
          <RoutePlaceholder
            title="Security"
            routePattern="/security"
            description="Platform guardrails, sandbox isolation, and evidence verification overview."
          />
        ),
      },
      {
        path: '/sample-passport',
        element: (
          <RoutePlaceholder
            title="Sample Trust Passport"
            routePattern="/sample-passport"
            description="Sample evidence record available without signing in."
          />
        ),
      },
      {
        path: '/signin',
        element: (
          <RoutePlaceholder
            title="Sign In"
            routePattern="/signin"
            description="GitHub, Google, and email-code sign-in flows land in A1-02."
            suggestedLink={{ to: '/app', label: 'Continue to Workspace' }}
          />
        ),
      },
      {
        element: <RequireAuth />,
        children: [
          {
            path: '/onboarding',
            element: (
              <RoutePlaceholder
                title="Onboarding"
                routePattern="/onboarding"
                description="Three skippable onboarding questions (A1-02)."
              />
            ),
          },
          {
            path: '/connect/github',
            element: (
              <RoutePlaceholder
                title="Connect GitHub"
                routePattern="/connect/github"
                description="Explained, revocable GitHub App access or sample-project path (A1-03)."
              />
            ),
          },
        ],
      },
    ],
  },
  {
    element: <RequireAuth />,
    children: [
      {
        element: <RequireOnboarding />,
        children: [
          {
            element: <AppLayout />,
            children: [
              {
                path: '/app',
                element: (
                  <RoutePlaceholder
                    title="Today"
                    routePattern="/app"
                    description="Questions, active progress, pending approvals, and recent results."
                  />
                ),
              },
              {
                path: '/projects',
                element: (
                  <RoutePlaceholder
                    title="Projects"
                    routePattern="/projects"
                    description="Connected repositories and sample project overview."
                  />
                ),
              },
              {
                path: '/projects/new',
                element: (
                  <RoutePlaceholder
                    title="New Project"
                    routePattern="/projects/new"
                    description="Choose a repository to analyze or start with the sample project."
                  />
                ),
              },
              {
                path: '/projects/:id',
                element: (
                  <RoutePlaceholder
                    title="Project Detail"
                    routePattern="/projects/:id"
                    description="Briefing, health status, limitations, permissions, and project rules."
                  />
                ),
              },
              {
                path: '/team',
                element: (
                  <RoutePlaceholder
                    title="My Team"
                    routePattern="/team"
                    description="Hired AI employees, roles, availability, and performance."
                  />
                ),
              },
              {
                path: '/team/hire',
                element: (
                  <RoutePlaceholder
                    title="Hire AI Employee"
                    routePattern="/team/hire"
                    description="Role catalogue for hiring AI engineering employees."
                  />
                ),
              },
              {
                path: '/team/:id',
                element: (
                  <RoutePlaceholder
                    title="AI Employee Profile"
                    routePattern="/team/:id"
                    description="Employee status, permissions, spending limit, and track record."
                  />
                ),
              },
              {
                path: '/team/:id/first-day',
                element: (
                  <RoutePlaceholder
                    title="First Day Experience"
                    routePattern="/team/:id/first-day"
                    description="Introduction, optional demo task, access grants, and spending limit."
                  />
                ),
              },
              {
                path: '/work',
                element: (
                  <RoutePlaceholder
                    title="Work"
                    routePattern="/work"
                    description="Tasks, plans, active runs, requested changes, and reviews."
                  />
                ),
              },
              {
                path: '/work/new',
                element: (
                  <RoutePlaceholder
                    title="New Task"
                    routePattern="/work/new"
                    description="Describe work in plain language to draft a Work Contract."
                  />
                ),
              },
              {
                path: '/work/:id',
                element: (
                  <RoutePlaceholder
                    title="Task Detail"
                    routePattern="/work/:id"
                    description="Work Contract, live activity timeline, and specialist collaboration."
                  />
                ),
              },
              {
                path: '/work/:id/review',
                element: (
                  <RoutePlaceholder
                    title="Review Result"
                    routePattern="/work/:id/review"
                    description="Diff review, check summary, warnings, and decision controls."
                  />
                ),
              },
              {
                path: '/work/:id/passport',
                element: (
                  <RoutePlaceholder
                    title="Trust Passport"
                    routePattern="/work/:id/passport"
                    description="Signed evidence record showing Proven, Checked, and Not verified items."
                  />
                ),
              },
              {
                path: '/knowledge',
                element: (
                  <RoutePlaceholder
                    title="Knowledge"
                    routePattern="/knowledge"
                    description="Project decisions, rules, and shared context."
                  />
                ),
              },
              {
                path: '/trust',
                element: (
                  <RoutePlaceholder
                    title="Trust"
                    routePattern="/trust"
                    description="Track records, spending limits, and Trust Passports."
                  />
                ),
              },
              {
                path: '/trust/:employeeId',
                element: (
                  <RoutePlaceholder
                    title="Employee Trust Record"
                    routePattern="/trust/:employeeId"
                    description="Per-employee verification history and performance summary."
                  />
                ),
              },
              {
                path: '/control-room',
                element: (
                  <RoutePlaceholder
                    title="Control Room"
                    routePattern="/control-room"
                    description="Live team overview, spending, health, and emergency stop-all controls."
                  />
                ),
              },
              {
                path: '/notifications',
                element: (
                  <RoutePlaceholder
                    title="Notifications"
                    routePattern="/notifications"
                    description="In-app alerts, deep links, and notification preferences."
                  />
                ),
              },
              {
                path: '/settings/*',
                element: (
                  <RoutePlaceholder
                    title="Settings"
                    routePattern="/settings/*"
                    description="Profile, connections, permissions matrix, and spending limits."
                  />
                ),
              },
            ],
          },
        ],
      },
    ],
  },
  {
    element: <PublicLayout />,
    children: [
      {
        path: '*',
        element: (
          <RoutePlaceholder
            title="Page Not Found"
            routePattern="*"
            description="No screen matches this URL."
            suggestedLink={{ to: '/', label: 'Back to Home' }}
          />
        ),
      },
    ],
  },
];

export function createAppRouter() {
  return createBrowserRouter(appRoutes);
}