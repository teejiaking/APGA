# Campus Room Booking Companion

A JavaFX 21 desktop application that lets students check room availability, book rooms, view past bookings, and ask campus questions — powered by **MCP (Model Context Protocol)** and **RAG (Retrieval-Augmented Generation)**.

## Architecture

```
┌─────────────────────────────────────────────┐
│            JavaFX UI (FXML + CSS)           │
│   Availability | Booking | My Bookings | AI │
└────────────────────┬────────────────────────┘
                     │ MVC
        ┌────────────▼────────────────┐
        │      MainController         │
        └──┬──────────┬──────────┬───┘
           │          │          │
    ┌──────▼──┐  ┌────▼──┐  ┌───▼──────────┐
    │   MCP   │  │  RAG  │  │  Booking     │
    │ Client  │  │Service│  │  File Svc    │
    │(HTTP/SSE│  │txt ↑  │  │  (CSV only)  │
    └────┬────┘  └───────┘  └──────────────┘
         │           │
    MCP Server   LlmService
  (localhost:3001)  (Anthropic API)
```

## Prerequisites

| Requirement | Version |
|---|---|
| Java | 17 or later |
| Maven | 3.8+ |
| MCP Server | Running on `http://localhost:3001` |
| Anthropic API key | For the AI chat feature |

## Configuration

The app reads two environment variables:

```bash
export ANTHROPIC_API_KEY=sk-ant-...       # Required for Campus AI tab
export MCP_SERVER_URL=http://localhost:3001  # Optional, this is the default
```

## Build and Run

```bash
# 1. Start the Campus Information MCP server (provided separately)

# 2. Export your API key
export ANTHROPIC_API_KEY=sk-ant-...

# 3. Build and run
mvn clean javafx:run
```

## Knowledge Base

The RAG knowledge base lives in `data/knowledge/`:
- `handbook.txt` — booking policy, appointments, leave rules
- `facilities.txt` — room list, capacities, equipment, opening hours
- `faq.txt` — frequently asked questions

Edit these files to update the AI's grounding knowledge without recompiling.

## Features

| Tab | Description | MCP Used |
|---|---|---|
| Room Availability | Pick a date, filter by building, see which rooms are free | `check_room_availability` tool |
| Book Room | Fill the form, confirm via MCP, saved locally as CSV | `book_resource` tool |
| My Bookings | View your booking history from `data/bookings.csv` | (local file) |
| Campus AI | RAG + LLM Q&A grounded in local knowledge base + MCP | `search_campus_info` tool, `campus://facilities` resource, `campus_assistant` prompt |

## Data Storage

All booking data is stored in **`data/bookings.csv`** (plain text, no database).  
Format: `bookingRef,studentId,roomId,date,startTime,endTime,createdAt`

## Project Structure

```
src/main/java/com/beginsecure/ap_ga/
├── MainApplication.java          # JavaFX entry point
├── Launcher.java                 # Main-class shim (non-module path)
├── controller/
│   └── MainController.java       # MVC controller — all UI event handling
├── model/
│   ├── Booking.java              # Booking data + CSV serialisation
│   ├── RoomInfo.java             # Room availability data
│   └── ChatMessage.java          # Chat message for AI tab
└── service/
    ├── McpClientService.java     # Manual MCP HTTP/SSE client
    ├── RagService.java           # Local text-file RAG retrieval
    ├── LlmService.java           # Anthropic Messages API wrapper
    └── BookingFileService.java   # CSV read/write (no DB)

data/knowledge/                   # Editable knowledge base (RAG source)
data/bookings.csv                 # Booking records (created at runtime)
```
