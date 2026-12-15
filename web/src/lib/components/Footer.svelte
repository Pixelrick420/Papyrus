<script lang="ts">
  import { onMount } from 'svelte';
  import GithubMark from '$lib/components/GithubMark.svelte';
  import { REPO_URL } from '$lib/links';

  let currentYear = $state(new Date().getFullYear());

  onMount(() => {
    currentYear = new Date().getFullYear();
  });

  const links = [
    { href: REPO_URL, label: 'Repo' },
    { href: `${REPO_URL}/blob/main/PRIVACY_POLICY.md`, label: 'Privacy' },
    { href: `${REPO_URL}/blob/main/LICENSE`, label: 'License' },
  ];
</script>

<footer class="border-t border-neutral-200 dark:border-neutral-800">
  <div class="container flex flex-col items-center justify-between gap-4 py-8 sm:flex-row sm:gap-6">
    <p class="text-sm text-neutral-500 dark:text-neutral-400">&copy; {currentYear} Papyrus</p>

    <nav aria-label="Footer">
      <ul class="flex flex-wrap items-center justify-center gap-x-6 gap-y-2 text-sm">
        {#each links as link (link.label)}
          <li>
            <a
              href={link.href}
              target="_blank"
              rel="noopener noreferrer"
              class="inline-flex items-center gap-1.5 text-neutral-500 transition-colors hover:text-neutral-900 dark:text-neutral-400 dark:hover:text-neutral-100"
            >
              {#if link.label === 'GitHub'}<GithubMark size={14} />{/if}
              {link.label}
            </a>
          </li>
        {/each}
      </ul>
    </nav>
  </div>
</footer>
