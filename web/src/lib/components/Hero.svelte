<script lang="ts">
  import Button from '$lib/components/Button.svelte';
  import Icon from '$lib/components/Icon.svelte';
  import { APPTEKA_URL, LATEST_RELEASE_URL } from '$lib/links';

  const promises = [
    { icon: 'WifiOff', label: 'No internet permission' },
    { icon: 'Shield', label: 'No ads' },
    { icon: 'UserX', label: 'No accounts' },
    { icon: 'EyeOff', label: 'No analytics' },
  ];
</script>

<section
  class="relative flex min-h-svh items-center justify-center overflow-hidden pt-16"
  aria-labelledby="hero-heading"
>
  <div class="relative z-10 container py-16 lg:py-24">
    <div class="animate-fade-in-up mx-auto max-w-3xl text-center">
      <svg
        class="mx-auto mb-10 h-44 w-44 text-neutral-900 sm:h-56 sm:w-56 lg:h-64 lg:w-64 dark:text-neutral-100"
        xmlns="http://www.w3.org/2000/svg"
        viewBox="0 0 108 108"
        aria-hidden="true"
        focusable="false"
      >
        <g
          transform="translate(54 54) scale(2.5) translate(-54 -54)"
          fill="none"
          stroke="currentColor"
          stroke-width="2.5"
          stroke-linecap="round"
        >
          <path
            stroke-opacity="1"
            d="M41.06,37.125L48.94,37.125M50.06,40.5L65.81,40.5M42.19,43.875L48.94,43.875M41.06,47.25L44.44,47.25M55.69,50.625L64.69,50.625M39.94,57.375L53.44,57.375M43.31,70.875L50.06,70.875"
          />
          <path
            stroke-opacity="0.8"
            d="M53.44,37.125L62.44,37.125M59.44,43.875L64.69,43.875M41.06,54L47.81,54M41.06,64.125L51.19,64.125"
          />
          <path
            stroke-opacity="0.7"
            d="M39.94,40.5L46.69,40.5M53.44,43.875L55.69,43.875M47.81,47.25L68.06,47.25M39.94,50.625L50.06,50.625M52.31,54L61.31,54M42.19,60.75L48.94,60.75M39.94,67.5L45.56,67.5"
          />
        </g>
      </svg>

      <h1 id="hero-heading" class="h1 mb-6">Papyrus</h1>

      <p class="text-body mx-auto mb-10 max-w-4/5">
        Document viewer for Android
        <span class="hidden sm:inline">: PDF, Word, OpenDocument, EPUB, PowerPoint, Markdown,
        text and code.</span>
      </p>

      <div class="mb-5 flex flex-col items-center justify-center gap-4 sm:flex-row">
        <Button
          size="lg"
          class="w-60"
          href={LATEST_RELEASE_URL}
          target="_blank"
          rel="noopener noreferrer"
          aria-label="Download Papyrus for Android from GitHub Releases"
        >
          <Icon name="Download" size={20} aria-hidden="true" />
          Download APK
        </Button>
        <Button
          variant="secondary"
          size="lg"
          class="w-60"
          href={APPTEKA_URL}
          target="_blank"
          rel="noopener noreferrer"
          aria-label="Get Papyrus on Appteka"
        >
          <svg
            xmlns="http://www.w3.org/2000/svg"
            viewBox="0 0 24 24"
            width="26"
            height="26"
            fill="currentColor"
            aria-hidden="true"
            class="shrink-0"
          >
            <path
              d="M17.523 15.3414c-.5511 0-.9993-.4486-.9993-.9997s.4483-.9993.9993-.9993c.5511 0 .9993.4483.9993.9993.0001.5511-.4482.9997-.9993.9997m-11.046 0c-.5511 0-.9993-.4486-.9993-.9997s.4482-.9993.9993-.9993c.5511 0 .9993.4483.9993.9993 0 .5511-.4483.9997-.9993.9997m11.4045-6.02l1.9973-3.4592a.416.416 0 00-.1521-.5676.416.416 0 00-.5676.1521l-2.0223 3.503C15.5902 8.2439 13.8533 7.8508 12 7.8508s-3.5902.3931-5.1367 1.0989L4.841 5.4467a.4161.4161 0 00-.5677-.1521.4157.4157 0 00-.1521.5676l1.9973 3.4592C2.6889 11.1867.3432 14.6589 0 18.761h24c-.3435-4.1021-2.6892-7.5743-6.1185-9.4396"
            />
          </svg>
          &nbsp; Get it on Appteka
        </Button>
      </div>
      <div
        class="mt-14 flex flex-wrap items-center justify-center gap-x-8 gap-y-3 text-sm text-neutral-500 dark:text-neutral-400"
      >
          {#each promises as promise (promise.label)}
            <span class="flex items-center gap-2">
              <Icon
                name={promise.icon}
                size={16}
                aria-hidden="true"
                class="text-primary-600 dark:text-primary-300"
              />
              <span class="hidden sm:inline">{promise.label}</span>
            </span>
          {/each}
      </div>
    </div>
  </div>
</section>
