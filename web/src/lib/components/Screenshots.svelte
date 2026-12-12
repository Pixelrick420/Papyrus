<script lang="ts">
  import Carousel from '$lib/components/Carousel.svelte';

  const screenshots = [
    {
      src: '/screenshots/home.webp',
      alt: 'The Papyrus library screen',
    },
    {
      src: '/screenshots/filter.webp',
      alt: 'The sort and filter sheet with a file-type filter applied',
    },
    {
      src: '/screenshots/search.webp',
      alt: 'Search across the library for the word moon',
    },
    {
      src: '/screenshots/pdf.webp',
      alt: 'A PDF open in the viewer with zoom, links, outline and go to page',
    },
    {
      src: '/screenshots/md.webp',
      alt: 'A Markdown document with headings, a table, a checklist and code',
    },
    {
      src: '/screenshots/find.webp',
      alt: 'Find in file with the current match highlighted',
    },
    {
      src: '/screenshots/tts.webp',
      alt: 'Read aloud with sentence and word highlighting',
    },
    {
      src: '/screenshots/info.webp',
      alt: 'The file info sheet showing name, format, size and content URI',
    },
    {
      src: '/screenshots/slides.webp',
      alt: 'A PowerPoint presentation open in the viewer',
    },
    {
      src: '/screenshots/diagram.webp',
      alt: 'A Mermaid flowchart and a formula in a Markdown document',
    },
    {
      src: '/screenshots/table.webp',
      alt: 'A CSV file shown as a table with a bold header row',
    },
    {
      src: '/screenshots/settings.webp',
      alt: 'The Papyrus settings screen with appearance options',
    },
  ];
</script>

<section id="screenshots" class="section" aria-labelledby="screenshots-heading">
  <div class="container text-center">
    <header class="animate-fade-in-up mx-auto mb-16 max-w-3xl">
      <span
        class="bg-primary-50 text-primary-600 dark:bg-primary-400/10 dark:text-primary-300 mb-4 inline-block rounded-full px-3 py-1 text-sm font-medium"
      >
        Screenshots
      </span>
      <h2 id="screenshots-heading" class="h2 mb-4">See Papyrus in Action</h2>
    </header>

    <Carousel
      items={screenshots}
      autoPlay={false}
      showArrows={true}
      showDots={true}
      class="animate-fade-in-up mx-auto max-w-[614px] delay-1"
    />
  </div>
</section>
