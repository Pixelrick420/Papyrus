<script lang="ts">
  import { cn } from '$lib/utils/cn';
  import Icon from '$lib/components/Icon.svelte';
  import GithubMark from '$lib/components/GithubMark.svelte';
  import { REPO_URL } from '$lib/links';

  interface Props {
    /** `compact` hides the label on narrow screens (used in the navbar). */
    compact?: boolean;
    class?: string;
  }

  let { compact = false, class: classProp = '' }: Props = $props();
</script>

<a
  href={REPO_URL}
  target="_blank"
  rel="noopener noreferrer"
  aria-label="Star Papyrus on GitHub"
  class={cn(
    'group inline-flex items-center gap-2 rounded-full border border-neutral-300 bg-white/70 px-4 py-2 text-sm font-medium text-neutral-800 shadow-sm backdrop-blur transition-all duration-150',
    'hover:border-amber-400 hover:bg-amber-50 hover:shadow-md',
    'dark:border-neutral-700 dark:bg-neutral-900/70 dark:text-neutral-100 dark:hover:border-amber-400/70 dark:hover:bg-amber-400/10',
    compact && 'px-3 sm:px-4',
    classProp
  )}
>
  <GithubMark size={18} />
  <Icon
    name="Star"
    size={16}
    class="text-amber-500 transition-transform duration-200 group-hover:scale-125 group-hover:rotate-12 group-hover:fill-amber-400"
  />
</a>
